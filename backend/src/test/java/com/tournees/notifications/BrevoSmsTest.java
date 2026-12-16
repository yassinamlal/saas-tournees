package com.tournees.notifications;

import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** Appel à l'API SMS de Brevo, avec un faux serveur HTTP. */
class BrevoSmsTest {

    @Test
    void envoieLeSmsALApiDeBrevo() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer brevo = MockRestServiceServer.bindTo(builder).build();
        brevo.expect(requestTo("https://brevo.test/v3/transactionalSMS/sms"))
            .andExpect(method(HttpMethod.POST))
            .andExpect(header("api-key", "cle-de-test"))
            .andExpect(content().json("""
                {"sender": "PrimeursDem", "recipient": "33612345678", "content": "Bonjour", "type": "transactional"}
                """))
            .andRespond(withSuccess("{\"messageId\": 1}", org.springframework.http.MediaType.APPLICATION_JSON));

        new BrevoSms(builder, "https://brevo.test", "cle-de-test", "Primeurs Démo")
            .envoyer(new SmsClient("+33612345678", "Primeurs Démo", "Bonjour"));
        brevo.verify();
    }

    @Test
    void uneErreurDeBrevoRemontePourQueKafkaRetente() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer brevo = MockRestServiceServer.bindTo(builder).build();
        brevo.expect(requestTo("https://brevo.test/v3/transactionalSMS/sms")).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        var sms = new BrevoSms(builder, "https://brevo.test", "cle", "Livraison");
        assertThatThrownBy(() -> sms.envoyer(new SmsClient("+33612345678", "P", "x")))
            .isInstanceOf(RestClientException.class);
    }
}
