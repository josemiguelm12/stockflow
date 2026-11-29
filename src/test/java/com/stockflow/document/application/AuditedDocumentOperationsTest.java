package com.stockflow.document.application;

import com.stockflow.audit.application.AuditRecorder;
import com.stockflow.audit.domain.AuditAction;
import com.stockflow.audit.domain.AuditEntityType;
import com.stockflow.audit.domain.AuditEntry;
import com.stockflow.document.domain.Document;
import com.stockflow.document.domain.InvalidDocumentException;
import com.stockflow.identity.application.UserAdministrationRepository;
import com.stockflow.identity.application.UserAdministrationRepository.ManagedUser;
import com.stockflow.support.InMemoryAuditLogRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.io.ByteArrayInputStream;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Eventos 3 y 4 (RF-AUD-03): subida y eliminación lógica de documentos, y compensación del archivo físico. */
class AuditedDocumentOperationsTest {

    private static final UUID OWNER = UUID.fromString("00000000-0000-0000-0000-0000000a4501");
    private static final UUID OTHER = UUID.fromString("00000000-0000-0000-0000-0000000a4502");
    private static final UUID DOCUMENT_ID = UUID.fromString("00000000-0000-0000-0000-0000000a4503");
    private static final Instant NOW = Instant.parse("2026-06-13T11:00:00Z");

    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private final InMemoryAuditLogRepository auditLog = new InMemoryAuditLogRepository();
    private final AuditRecorder audit = new AuditRecorder(auditLog, clock);
    private final UserAdministrationRepository users = mock(UserAdministrationRepository.class);
    private final DocumentActorAuthorizer authorizer = new DocumentActorAuthorizer(users);
    private final DocumentRepository documents = mock(DocumentRepository.class);
    private final DocumentContentStorage storage = mock(DocumentContentStorage.class);

    private final UploadDocument upload = new UploadDocument(documents, storage, authorizer, clock, audit);
    private final DeleteDocument delete = new DeleteDocument(documents, authorizer, clock, audit);

    @BeforeEach
    void actors() {
        when(users.find(OWNER)).thenReturn(Optional.of(new ManagedUser(OWNER, "o@example.test", "STANDARD",
                "ACTIVE", true)));
        when(users.find(OTHER)).thenReturn(Optional.of(new ManagedUser(OTHER, "x@example.test", "STANDARD",
                "ACTIVE", true)));
        // Las pruebas unitarias no levantan Spring: se abre a mano el contexto de sincronización de la transacción.
        TransactionSynchronizationManager.initSynchronization();
    }

    @AfterEach
    void clearSynchronization() {
        TransactionSynchronizationManager.clear();
    }

    private UploadDocument.Upload file() {
        return new UploadDocument.Upload("secret-contract.pdf", "application/pdf", 5,
                new ByteArrayInputStream(new byte[]{1, 2, 3, 4, 5}));
    }

    // ---- 3. subida ----

    @Test
    void uploadingADocumentRecordsExplicitNonExistenceBeforeAndMinimalMetadataAfter() {
        // Act
        Document created = upload.upload(OWNER, file());

        // Assert
        AuditEntry entry = auditLog.only();
        assertThat(entry.id()).isNotNull();
        assertThat(entry.actorUserId()).isEqualTo(OWNER);
        assertThat(entry.action()).isEqualTo(AuditAction.DOCUMENT_UPLOADED);
        assertThat(entry.entityType()).isEqualTo(AuditEntityType.DOCUMENT);
        assertThat(entry.entityId()).isEqualTo(created.id());
        assertThat(entry.occurredAt()).isEqualTo(NOW);
        assertThat(entry.previousValue()).isEqualTo(Map.of("exists", false));
        assertThat(entry.newValue()).isEqualTo(
                Map.of("exists", true, "deleted", false, "mediaType", "application/pdf", "sizeBytes", 5L));
    }

    @Test
    void theUploadAuditEntryHoldsNeitherBinaryContentNorTheOriginalFilenameNorStorageKey() {
        Document created = upload.upload(OWNER, file());

        String text = auditLog.only().toString();
        assertThat(text).doesNotContain("secret-contract", created.storageKey().toString());
        assertThat(auditLog.only().newValue().keySet()).containsExactlyInAnyOrder("exists", "deleted", "mediaType",
                "sizeBytes");
    }

    @Test
    void aRejectedUploadLeavesNoAuditEntry() {
        UploadDocument.Upload empty = new UploadDocument.Upload("a.pdf", "application/pdf", 0,
                new ByteArrayInputStream(new byte[0]));

        assertThatThrownBy(() -> upload.upload(OWNER, empty)).isInstanceOf(InvalidDocumentException.class);

        assertThat(auditLog.entries()).isEmpty();
    }

    @Test
    void ifTheAuditWriteFailsTheUploadFailsAndTheStoredFileIsDiscardedAfterRollback() throws Exception {
        // Arrange: la auditoría falla después de escribir el archivo y guardar los metadatos
        AuditRecorder failing = new AuditRecorder(new InMemoryAuditLogRepository() {
            @Override
            public void insert(AuditEntry entry) {
                throw new IllegalStateException("audit store down");
            }
        }, clock);
        UploadDocument failingUpload = new UploadDocument(documents, storage, authorizer, clock, failing);

        // Act
        assertThatThrownBy(() -> failingUpload.upload(OWNER, file()))
                .isInstanceOf(IllegalStateException.class).hasMessage("audit store down");

        // Assert: el archivo se escribió, y al terminar la transacción sin commit se compensa descartándolo
        verify(storage).store(any(UUID.class), any());
        verify(storage, never()).discard(any());
        for (TransactionSynchronization synchronization : TransactionSynchronizationManager.getSynchronizations()) {
            synchronization.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);
        }
        verify(storage).discard(any(UUID.class));
    }

    @Test
    void aCommittedUploadDoesNotDiscardTheStoredFile() throws Exception {
        upload.upload(OWNER, file());

        for (TransactionSynchronization synchronization : TransactionSynchronizationManager.getSynchronizations()) {
            synchronization.afterCompletion(TransactionSynchronization.STATUS_COMMITTED);
        }

        verify(storage, never()).discard(any());
    }

    // ---- 4. eliminación lógica ----

    @Test
    void deletingADocumentRecordsExistingActiveToExistingDeleted() {
        // Arrange
        Document active = Document.create(DOCUMENT_ID, OWNER, "a.pdf", "application/pdf", 5, UUID.randomUUID(),
                Instant.parse("2026-06-01T00:00:00Z"));
        when(documents.lockActiveById(DOCUMENT_ID)).thenReturn(Optional.of(active));
        when(documents.markDeleted(DOCUMENT_ID, NOW)).thenReturn(true);

        // Act
        delete.delete(OWNER, DOCUMENT_ID);

        // Assert
        AuditEntry entry = auditLog.only();
        assertThat(entry.id()).isNotNull();
        assertThat(entry.actorUserId()).isEqualTo(OWNER);
        assertThat(entry.action()).isEqualTo(AuditAction.DOCUMENT_DELETED);
        assertThat(entry.entityType()).isEqualTo(AuditEntityType.DOCUMENT);
        assertThat(entry.entityId()).isEqualTo(DOCUMENT_ID);
        assertThat(entry.occurredAt()).isEqualTo(NOW);
        assertThat(entry.previousValue()).isEqualTo(Map.of("exists", true, "deleted", false));
        assertThat(entry.newValue()).isEqualTo(Map.of("exists", true, "deleted", true));
    }

    @Test
    void deletingSomeoneElsesDocumentIsDeniedAndLeavesNoAuditEntry() {
        Document active = Document.create(DOCUMENT_ID, OWNER, "a.pdf", "application/pdf", 5, UUID.randomUUID(),
                Instant.parse("2026-06-01T00:00:00Z"));
        when(documents.lockActiveById(DOCUMENT_ID)).thenReturn(Optional.of(active));

        assertThatThrownBy(() -> delete.delete(OTHER, DOCUMENT_ID)).isInstanceOf(DocumentAccessDeniedException.class);

        assertThat(auditLog.entries()).isEmpty();
        verify(documents, never()).markDeleted(any(), any());
    }

    @Test
    void deletingAMissingDocumentLeavesNoAuditEntry() {
        when(documents.lockActiveById(DOCUMENT_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> delete.delete(OWNER, DOCUMENT_ID)).isInstanceOf(DocumentNotFoundException.class);

        assertThat(auditLog.entries()).isEmpty();
    }

    @Test
    void ifTheAuditWriteFailsTheDeletionFailsWithTheAuditError() {
        // Arrange
        Document active = Document.create(DOCUMENT_ID, OWNER, "a.pdf", "application/pdf", 5, UUID.randomUUID(),
                Instant.parse("2026-06-01T00:00:00Z"));
        when(documents.lockActiveById(DOCUMENT_ID)).thenReturn(Optional.of(active));
        when(documents.markDeleted(DOCUMENT_ID, NOW)).thenReturn(true);
        AuditRecorder failing = new AuditRecorder(new InMemoryAuditLogRepository() {
            @Override
            public void insert(AuditEntry entry) {
                throw new IllegalStateException("audit store down");
            }
        }, clock);

        // Act / Assert (la reversión real de markDeleted se comprueba en AuditPersistenceIT)
        assertThatThrownBy(() -> new DeleteDocument(documents, authorizer, clock, failing).delete(OWNER, DOCUMENT_ID))
                .isInstanceOf(IllegalStateException.class);
    }
}
