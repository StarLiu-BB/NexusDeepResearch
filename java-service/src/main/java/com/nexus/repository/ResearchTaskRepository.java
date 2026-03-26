package com.nexus.repository;

import com.nexus.entity.ResearchTask;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ResearchTaskRepository extends JpaRepository<ResearchTask, String> {
}
