package com.tournees.notifications;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** SMS désactivés : rien ne part, une ligne de journal suffit. */
@Component
@ConditionalOnProperty(name = "tournees.sms.fournisseur", havingValue = "aucun")
class AucunSms implements EnvoiSms {

    private static final Logger log = LoggerFactory.getLogger(AucunSms.class);

    @Override
    public void envoyer(SmsClient sms) {
        log.debug("SMS non envoyé (fournisseur « aucun ») à {}", sms.destinataire());
    }
}
