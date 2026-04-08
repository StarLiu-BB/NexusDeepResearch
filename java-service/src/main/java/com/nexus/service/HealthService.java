package com.nexus.service;

import com.nexus.dto.AdminHealthResponse;
import com.nexus.dto.HealthResponse;
import com.nexus.entity.ResearchTask;
import com.nexus.entity.ResearchTaskStatus;
import com.nexus.repository.ResearchTaskRepository;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javax.sql.DataSource;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestTemplate;

@Service
@Transactional(readOnly = true)
public class HealthService {

    private final JdbcTemplate jdbcTemplate;
    private final StringRedisTemplate stringRedisTemplate;
    private final RestTemplate restTemplate;
    private final ResearchTaskRepository researchTaskRepository;
    private final SseEmitterService sseEmitterService;

    public HealthService(
            DataSource dataSource,
            StringRedisTemplate stringRedisTemplate,
            RestTemplate restTemplate,
            ResearchTaskRepository researchTaskRepository,
            SseEmitterService sseEmitterService
    ) {
        this.jdbcTemplate = new JdbcTemplate(dataSource);
        this.stringRedisTemplate = stringRedisTemplate;
        this.restTemplate = restTemplate;
        this.researchTaskRepository = researchTaskRepository;
        this.sseEmitterService = sseEmitterService;
    }

    public HealthResponse javaHealth() {
        return new HealthResponse("ok", "configured", "java-service");
    }

    public AdminHealthResponse adminHealth() {
        Map<String, Object> pythonHealth = pythonHealth();
        String mysql = pingMysql() ? "ok" : "down";
        String redis = pingRedis() ? "ok" : "down";
        String python = "ok".equals(String.valueOf(pythonHealth.getOrDefault("status", "down"))) ? "ok" : "down";
        String milvus = String.valueOf(pythonHealth.getOrDefault("milvus", python));
        int queuedTasks = (int) researchTaskRepository.count(activeTaskSpecification());
        return new AdminHealthResponse(
                mysql.equals("ok") && redis.equals("ok") && python.equals("ok") ? "ok" : "degraded",
                "ok",
                python,
                mysql,
                redis,
                milvus,
                sseEmitterService.activeEmitterCount(),
                queuedTasks
        );
    }

    private boolean pingMysql() {
        try {
            Integer result = jdbcTemplate.queryForObject("SELECT 1", Integer.class);
            return result != null && result == 1;
        } catch (Exception exception) {
            return false;
        }
    }

    private boolean pingRedis() {
        try {
            String result = stringRedisTemplate.getConnectionFactory().getConnection().ping();
            return "PONG".equalsIgnoreCase(result);
        } catch (Exception exception) {
            return false;
        }
    }

    private Map<String, Object> pythonHealth() {
        try {
            Map<String, Object> response = restTemplate.getForObject("/api/health", Map.class);
            return response == null ? Map.of("status", "down") : response;
        } catch (Exception exception) {
            return Map.of("status", "down", "milvus", "down");
        }
    }

    private Specification<ResearchTask> activeTaskSpecification() {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(root.get("status").in(
                    ResearchTaskStatus.PENDING,
                    ResearchTaskStatus.RUNNING,
                    ResearchTaskStatus.RETRIEVING,
                    ResearchTaskStatus.ANALYZING,
                    ResearchTaskStatus.GENERATING_REPORT,
                    ResearchTaskStatus.RETRYING
            ));
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }
}
