package com.nexus.repository;

import com.nexus.entity.ResearchTask;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ResearchTaskRepository extends JpaRepository<ResearchTask, String>, JpaSpecificationExecutor<ResearchTask> {
}
