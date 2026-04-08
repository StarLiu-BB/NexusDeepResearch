package com.nexus.repository;

import com.nexus.entity.TaskEvent;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TaskEventRepository extends JpaRepository<TaskEvent, Long> {

    List<TaskEvent> findByTaskIdOrderByIdAsc(String taskId);

    List<TaskEvent> findByTaskIdAndIdGreaterThanOrderByIdAsc(String taskId, Long lastEventId);
}
