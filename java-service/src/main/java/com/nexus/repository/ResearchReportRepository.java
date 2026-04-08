package com.nexus.repository;

import com.nexus.entity.ResearchReport;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ResearchReportRepository extends JpaRepository<ResearchReport, String> {

    Optional<ResearchReport> findByTaskId(String taskId);
}
