package com.ferreteriavm.api.aiadmin;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WhatsappConversationRepository extends JpaRepository<WhatsappConversation, Long> {

    Optional<WhatsappConversation> findByRemoteJid(String remoteJid);

    List<WhatsappConversation> findAllByOrderByLastMessageAtDescIdDesc();

    List<WhatsappConversation> findByStatusOrderByLastMessageAtDescIdDesc(ConversationStatus status);
}
