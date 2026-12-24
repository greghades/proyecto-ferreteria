package com.ferreteriavm.api.aiadmin;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AdminNotificationRepository extends JpaRepository<AdminNotification, Long> {

    List<AdminNotification> findAllByOrderByCreatedAtDescIdDesc();

    List<AdminNotification> findByReadFalseOrderByCreatedAtDescIdDesc();

    long countByReadFalse();

    boolean existsByDedupeKeyAndReadFalse(String dedupeKey);
}
