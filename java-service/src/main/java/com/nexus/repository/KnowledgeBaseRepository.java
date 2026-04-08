package com.nexus.repository;

import com.nexus.entity.KnowledgeBase;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface KnowledgeBaseRepository extends JpaRepository<KnowledgeBase, String> {

    List<KnowledgeBase> findByUserIdOrderByCreatedAtDesc(String userId);
}
