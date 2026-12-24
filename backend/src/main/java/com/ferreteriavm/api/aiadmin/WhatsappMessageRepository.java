package com.ferreteriavm.api.aiadmin;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WhatsappMessageRepository extends JpaRepository<WhatsappMessage, Long> {

    List<WhatsappMessage> findByConversationIdOrderByCreatedAtAscIdAsc(Long conversationId);
}
