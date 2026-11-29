package com.stockflow.document.application;

import com.stockflow.audit.application.AuditTrail;
import com.stockflow.audit.domain.AuditAction;
import com.stockflow.document.domain.Document;
import com.stockflow.document.domain.InvalidDocumentException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.io.InputStream;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Service
public class UploadDocument {
    private final DocumentRepository documents; private final DocumentContentStorage storage;
    private final DocumentActorAuthorizer authorizer; private final Clock clock; private final AuditTrail audit;
    public UploadDocument(DocumentRepository documents, DocumentContentStorage storage, DocumentActorAuthorizer authorizer, Clock clock, AuditTrail audit) {
        this.documents=documents; this.storage=storage; this.authorizer=authorizer; this.clock=clock; this.audit=audit;
    }
    @Transactional
    public Document upload(UUID actorId, Upload upload) {
        authorizer.requireActive(actorId);
        if (upload == null || upload.content() == null || upload.sizeBytes() <= 0) throw new InvalidDocumentException("file is required and must not be empty");
        Document document = Document.create(UUID.randomUUID(), actorId, upload.filename(), upload.mediaType(), upload.sizeBytes(), UUID.randomUUID(), Instant.now(clock));
        try { storage.store(document.storageKey(), upload.content()); }
        catch (Exception ex) { throw new DocumentStorageException(ex); }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCompletion(int status) { if (status != STATUS_COMMITTED) try { storage.discard(document.storageKey()); } catch (Exception ignored) { } }
        });
        documents.save(document);
        // Si el registro de auditoría falla, la transacción se revierte y afterCompletion descarta el archivo
        // físico ya escrito (compensación). Solo metadatos mínimos: ni contenido ni nombre de archivo.
        audit.record(actorId, AuditAction.DOCUMENT_UPLOADED, document.id(),
                Map.of("exists", false),
                Map.of("exists", true, "deleted", false, "mediaType", document.mediaType(),
                        "sizeBytes", document.sizeBytes()));
        return document;
    }
    public record Upload(String filename, String mediaType, long sizeBytes, InputStream content) { }
}
