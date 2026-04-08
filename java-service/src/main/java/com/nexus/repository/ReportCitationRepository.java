package com.nexus.repository;

import com.nexus.entity.ReportCitation;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReportCitationRepository extends JpaRepository<ReportCitation, String> {

    List<ReportCitation> findByTaskIdOrderByCreatedAtAsc(String taskId);

    void deleteByReportId(String reportId);
}
