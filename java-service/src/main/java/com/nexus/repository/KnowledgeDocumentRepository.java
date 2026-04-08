package com.nexus.repository;

import com.nexus.entity.KnowledgeDocument;
import com.nexus.entity.KnowledgeDocumentStatus;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface KnowledgeDocumentRepository extends JpaRepository<KnowledgeDocument, String> {

    Optional<KnowledgeDocument> findByKbIdAndFileHash(String kbId, String fileHash);

    List<KnowledgeDocument> findByKbIdOrderByCreatedAtDesc(String kbId);

    List<KnowledgeDocument> findByKbIdAndStatusNotOrderByCreatedAtAsc(String kbId, KnowledgeDocumentStatus status);
}
