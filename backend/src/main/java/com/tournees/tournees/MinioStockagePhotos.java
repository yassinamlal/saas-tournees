package com.tournees.tournees;

import java.io.InputStream;

import io.minio.BucketExistsArgs;
import io.minio.GetObjectArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.StatObjectArgs;
import io.minio.StatObjectResponse;
import io.minio.errors.ErrorResponseException;
import io.minio.errors.MinioException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
class MinioStockagePhotos implements StockagePhotos {

    private static final Logger log = LoggerFactory.getLogger(MinioStockagePhotos.class);

    private final MinioClient client;
    private final String bucket;
    private volatile boolean bucketPret;

    MinioStockagePhotos(
        @Value("${tournees.stockage.url:http://localhost:9000}") String url,
        @Value("${tournees.stockage.utilisateur:tournees}") String utilisateur,
        @Value("${tournees.stockage.mot-de-passe:tournees-secret}") String motDePasse,
        @Value("${tournees.stockage.bucket:preuves-livraison}") String bucket) {
        this.client = MinioClient.builder().endpoint(url).credentials(utilisateur, motDePasse).build();
        this.bucket = bucket;
    }

    @Override
    public void enregistrer(String cle, String typeContenu, long taille, InputStream contenu) {
        try {
            creerBucketSiBesoin();
            client.putObject(PutObjectArgs.builder()
                .bucket(bucket)
                .object(cle)
                .stream(contenu, taille, -1L)
                .contentType(typeContenu)
                .build());
        } catch (MinioException | RuntimeException e) {
            log.warn("Enregistrement de la photo {} impossible", cle, e);
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "Stockage des photos indisponible, réessaie dans un instant");
        }
    }

    @Override
    public FichierStocke lire(String cle) {
        try {
            StatObjectResponse infos = client.statObject(StatObjectArgs.builder().bucket(bucket).object(cle).build());
            InputStream contenu = client.getObject(GetObjectArgs.builder().bucket(bucket).object(cle).build());
            return new FichierStocke(infos.contentType(), infos.size(), contenu);
        } catch (ErrorResponseException e) {
            if ("NoSuchKey".equals(e.errorResponse().code()) || "NoSuchBucket".equals(e.errorResponse().code())) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Photo introuvable dans le stockage");
            }
            throw indisponible(cle, e);
        } catch (MinioException | RuntimeException e) {
            throw indisponible(cle, e);
        }
    }

    private static ResponseStatusException indisponible(String cle, Exception e) {
        log.warn("Lecture de la photo {} impossible", cle, e);
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
            "Stockage des photos indisponible, réessaie dans un instant");
    }

    private void creerBucketSiBesoin() throws MinioException {
        if (bucketPret) {
            return;
        }
        if (!client.bucketExists(BucketExistsArgs.builder().bucket(bucket).build())) {
            client.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
        }
        bucketPret = true;
    }
}
