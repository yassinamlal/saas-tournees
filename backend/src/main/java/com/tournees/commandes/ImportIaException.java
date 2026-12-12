package com.tournees.commandes;

/**
 * Échec de l'import IA. {@code statutHttp} est le code renvoyé au gérant :
 * 503 si l'IA est indisponible ou non configurée, 422 si le document ne peut pas être traité.
 */
public class ImportIaException extends RuntimeException {

    private final int statutHttp;

    public ImportIaException(int statutHttp, String message, Throwable cause) {
        super(message, cause);
        this.statutHttp = statutHttp;
    }

    public ImportIaException(int statutHttp, String message) {
        this(statutHttp, message, null);
    }

    public int statutHttp() {
        return statutHttp;
    }
}
