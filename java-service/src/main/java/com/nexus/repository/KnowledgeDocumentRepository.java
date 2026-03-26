package com.nexus.repository;

import com.nexus.entity.KnowledgeDocument;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface KnowledgeDocumentRepository extends JpaRepository<KnowledgeDocument, String> {

    Optional<KnowledgeDocument> findByFileHash(String fileHash);
}
