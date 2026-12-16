package com.tournees;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jayway.jsonpath.JsonPath;
import com.tournees.notifications.EmailClient;
import com.tournees.notifications.EnvoiSms;
import com.tournees.notifications.SmsClient;
import com.tournees.notifications.Messagerie;
import com.tournees.tournees.Evenements.LivraisonValidee;
import com.tournees.tournees.StockagePhotos;

import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Notifications des clients livrés, de bout en bout : API → événement → table de publication
 * → Kafka (vrai broker, Testcontainers) → consommateur « notifications » → messagerie (doublure).
 */
@SpringBootTest(properties = "tournees.notifications.actives=true")
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class NotificationsTest {

    /** Le temps pour un événement de traverser Kafka. */
    static final int DELAI_MS = 30_000;

    @Autowired
    MockMvc mvc;

    @Autowired
    KafkaTemplate<Object, Object> kafka;

    @Autowired
    ObjectMapper json;

    @MockitoBean
    Messagerie messagerie;

    @MockitoBean
    EnvoiSms envoiSms;

    @MockitoBean
    StockagePhotos stockage;

    record Arret(String id, String tourneeId, String commandeId) {
    }

    /** Commande du jour pour un client avec e-mail, puis sa tournée (ce qui l'annonce au client). */
    Arret arretDuJour(String client, String email) throws Exception {
        return arretDuJour(client, email, null);
    }

    Arret arretDuJour(String client, String email, String telephone) throws Exception {
        String aujourdHui = LocalDate.now(ZoneId.of("Europe/Paris")).toString();
        String commande = mvc.perform(post("/api/commandes").with(TourneeFlowTest.gerant())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"clientNom": "%s", "adresse": "5 place des Terreaux, Lyon", "dateLivraison": "%s",
                     "finCreneau": "11:00", "clientEmail": %s, "clientTelephone": %s}
                    """.formatted(client, aujourdHui, json(email), json(telephone))))
            .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String commandeId = JsonPath.read(commande, "$.id");
        String tournee = mvc.perform(post("/api/tournees").with(TourneeFlowTest.gerant())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"date": "%s", "chauffeurId": "%s", "commandeIds": ["%s"]}
                    """.formatted(aujourdHui, TourneeFlowTest.CHAUFFEUR_ID, commandeId)))
            .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return new Arret(JsonPath.read(tournee, "$.arrets[0].id"), JsonPath.read(tournee, "$.id"), commandeId);
    }

    static EmailClient pour(String destinataire, String debutSujet) {
        return argThat((EmailClient e) -> e != null && e.destinataire().equals(destinataire)
            && e.sujet().startsWith(debutSujet));
    }

    @Test
    void leClientEstPrevenuQuandSaTourneeEstValidee() throws Exception {
        arretDuJour("Notif Annonce", "annonce@client.test");

        verify(messagerie, timeout(DELAI_MS)).envoyer(pour("annonce@client.test", "Livraison prévue"));
    }

    @Test
    void leClientRecoitLaPhotoDeSaLivraison() throws Exception {
        Arret arret = arretDuJour("Notif Livrée", "livree@client.test");
        byte[] jpeg = {(byte) 0xFF, (byte) 0xD8, 7, 7};
        String cle = JsonPath.read(mvc.perform(multipart("/api/arrets/{id}/photo", arret.id())
                .file(new MockMultipartFile("fichier", "l.jpg", "image/jpeg", jpeg)).with(TourneeFlowTest.chauffeur()))
            .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.cle");
        when(stockage.lire(cle))
            .thenAnswer(i -> new StockagePhotos.FichierStocke("image/jpeg", jpeg.length, new ByteArrayInputStream(jpeg)));

        mvc.perform(post("/api/arrets/{id}/livrer", arret.id()).with(TourneeFlowTest.chauffeur())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"photoCle\": \"%s\", \"nomReceptionnaire\": \"Paul\"}".formatted(cle)))
            .andExpect(status().isOk());

        ArgumentCaptor<EmailClient> email = ArgumentCaptor.forClass(EmailClient.class);
        verify(messagerie, timeout(DELAI_MS)).envoyer(pour("livree@client.test", "Votre commande a été livrée"));
        verify(messagerie, timeout(DELAI_MS).atLeastOnce()).envoyer(email.capture());
        EmailClient livree = email.getAllValues().stream()
            .filter(e -> e.destinataire().equals("livree@client.test") && e.sujet().startsWith("Votre commande"))
            .findFirst().orElseThrow();
        assertThat(livree.texte()).contains("Reçue par : Paul.").contains("photo");
        assertThat(livree.pieceJointe().contenu()).isEqualTo(jpeg);
        assertThat(livree.pieceJointe().nom()).isEqualTo("photo-livraison.jpg");
    }

    @Test
    void unClientAbsentEstPrevenuMaisPasUnRefus() throws Exception {
        Arret absent = arretDuJour("Notif Absent", "absent@client.test");
        Arret refus = arretDuJour("Notif Refus", "refus@client.test");
        for (var cas : new String[][] {{absent.id(), "CLIENT_ABSENT"}, {refus.id(), "REFUS"}}) {
            mvc.perform(post("/api/arrets/{id}/incident", cas[0]).with(TourneeFlowTest.chauffeur())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"type\": \"%s\"}".formatted(cas[1])))
                .andExpect(status().isOk());
        }

        verify(messagerie, timeout(DELAI_MS)).envoyer(pour("absent@client.test", "Livraison non effectuée"));
        verify(messagerie, after(3_000).never()).envoyer(pour("refus@client.test", "Livraison non effectuée"));
    }

    @Test
    void unEvenementRelivreParKafkaNEnvoiePasDeuxFoisLEmail() throws Exception {
        Arret arret = arretDuJour("Notif Doublon", "doublon@client.test");
        mvc.perform(post("/api/arrets/{id}/incident", arret.id()).with(TourneeFlowTest.chauffeur())
                .contentType(MediaType.APPLICATION_JSON).content("{\"type\": \"CLIENT_ABSENT\"}"))
            .andExpect(status().isOk());
        verify(messagerie, timeout(DELAI_MS)).envoyer(pour("doublon@client.test", "Livraison non effectuée"));

        // Comme si Kafka redélivrait deux fois un événement de livraison pour cet arrêt
        var evenement = new LivraisonValidee(UUID.fromString(arret.id()), UUID.fromString(arret.tourneeId()),
            UUID.fromString(arret.commandeId()), UUID.fromString("00000000-0000-0000-0000-000000000001"), Instant.now());
        var message = new ProducerRecord<Object, Object>("delivery.events", evenement.tenantId().toString(),
            json.writeValueAsBytes(evenement));
        message.headers().add("evenement", "LivraisonValidee".getBytes(StandardCharsets.UTF_8));
        kafka.send(message).get();
        kafka.send(message).get();

        verify(messagerie, timeout(DELAI_MS)).envoyer(pour("doublon@client.test", "Votre commande a été livrée"));
        verify(messagerie, after(3_000).times(1)).envoyer(pour("doublon@client.test", "Votre commande a été livrée"));
        verify(messagerie, after(0).times(1)).envoyer(pour("doublon@client.test", "Livraison non effectuée"));
    }

    static String json(String valeur) {
        return valeur == null ? "null" : "\"" + valeur + "\"";
    }

    static SmsClient smsPour(String numero, String debut) {
        return argThat((SmsClient s) -> s != null && s.destinataire().equals(numero) && s.texte().contains(debut));
    }

    @Test
    void unClientSansEmailEstPrevenuParSms() throws Exception {
        Arret arret = arretDuJour("Notif SMS", null, "06 39 98 00 11");

        verify(envoiSms, timeout(DELAI_MS)).envoyer(smsPour("+33639980011", "livraison prévue"));
        verify(envoiSms, timeout(DELAI_MS)).envoyer(argThat((SmsClient s) -> s != null
            && s.texte().contains("/ma-livraison/") && s.texte().startsWith("Primeurs Démo : ")));

        mvc.perform(post("/api/arrets/{id}/incident", arret.id()).with(TourneeFlowTest.chauffeur())
                .contentType(MediaType.APPLICATION_JSON).content("{\"type\": \"ADRESSE_INTROUVABLE\"}"))
            .andExpect(status().isOk());
        verify(envoiSms, timeout(DELAI_MS)).envoyer(smsPour("+33639980011", "n'a pas trouvé votre adresse"));
        verify(messagerie, after(1_000).never()).envoyer(argThat((EmailClient e) -> e != null && e.sujet().contains("Notif SMS")));
    }

    @Test
    void unClientAvecLesDeuxRecoitEmailEtSms() throws Exception {
        arretDuJour("Notif Deux", "deux@client.test", "+33 6 39 98 00 22");

        verify(messagerie, timeout(DELAI_MS)).envoyer(pour("deux@client.test", "Livraison prévue"));
        verify(envoiSms, timeout(DELAI_MS)).envoyer(smsPour("+33639980022", "livraison prévue"));
    }

    @Test
    void unNumeroInvalideEstRefuseALaSaisie() throws Exception {
        mvc.perform(post("/api/commandes").with(TourneeFlowTest.gerant())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"clientNom": "Notif Faux", "adresse": "1 rue A, Lyon", "dateLivraison": "2032-01-05",
                     "clientTelephone": "06 12"}
                    """))
            .andExpect(status().isBadRequest());
    }
}
