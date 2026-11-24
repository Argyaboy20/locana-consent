package com.locana.config;

import com.locana.security.JwtTokenProvider;
import com.locana.service.ConsentService;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.lang.NonNull;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketTransportRegistration;
import org.springframework.web.socket.server.HandshakeInterceptor;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    public static final String ATTR_USER_ID = "userId";

    private final JwtTokenProvider tokenProvider;
    private final ConsentService consentService;

    public WebSocketConfig(JwtTokenProvider tokenProvider, @Lazy ConsentService consentService) {
        this.tokenProvider = tokenProvider;
        this.consentService = consentService;
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.addEndpoint("/ws")
                .addInterceptors(new JwtHandshakeInterceptor(tokenProvider))
                .withSockJS();
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        registry.enableSimpleBroker("/topic");
        registry.setApplicationDestinationPrefixes("/app");
    }

    @Override
    public void configureClientInboundChannel(org.springframework.messaging.simp.config.ChannelRegistration registration) {
        registration.interceptors(new SubscriptionAuthInterceptor(consentService));
    }

    /** Ambil token dari query param ?token=... saat handshake SockJS, simpan userId di session. */
    static class JwtHandshakeInterceptor implements HandshakeInterceptor {
        private final JwtTokenProvider tokenProvider;

        JwtHandshakeInterceptor(JwtTokenProvider tokenProvider) {
            this.tokenProvider = tokenProvider;
        }

        @Override
        public boolean beforeHandshake(@NonNull ServerHttpRequest request, @NonNull ServerHttpResponse response,
                                        @NonNull WebSocketHandler wsHandler, @NonNull Map<String, Object> attributes) {
            String query = request.getURI().getQuery();
            if (query == null) return false;
            String token = null;
            for (String part : query.split("&")) {
                if (part.startsWith("token=")) {
                    token = part.substring("token=".length());
                }
            }
            if (token == null) return false;
            try {
                UUID userId = tokenProvider.validateAndGetUserId(token);
                attributes.put(ATTR_USER_ID, userId);
                return true;
            } catch (Exception e) {
                return false; // token invalid -> tolak handshake
            }
        }

        @Override
        public void afterHandshake(@NonNull ServerHttpRequest request, @NonNull ServerHttpResponse response,
                                    @NonNull WebSocketHandler wsHandler, Exception ex) { }
    }

    /**
     * Penjaga semua pesan STOMP dari klien (whitelist: yang tidak dikenal ditolak).
     * - SUBSCRIBE hanya boleh ke /topic/location.{ownerId}.{granteeId} (granteeId harus dirinya sendiri
     *   dan punya izin aktif ke ownerId) atau /topic/consent.{idSendiri}. Pola wildcard ditolak.
     * - SEND hanya boleh ke /app/..., supaya klien tidak bisa memalsukan pesan ke topic.
     */
    static class SubscriptionAuthInterceptor implements ChannelInterceptor {
        private static final String UUID_RE = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";
        private static final Pattern LOCATION_DEST =
                Pattern.compile("/topic/location\\.(" + UUID_RE + ")\\.(" + UUID_RE + ")");
        private static final Pattern CONSENT_DEST =
                Pattern.compile("/topic/consent\\.(" + UUID_RE + ")");

        private final ConsentService consentService;

        SubscriptionAuthInterceptor(ConsentService consentService) {
            this.consentService = consentService;
        }

        @Override
        public Message<?> preSend(@NonNull Message<?> message, @NonNull MessageChannel channel) {
            StompHeaderAccessor accessor = StompHeaderAccessor.wrap(message);
            StompCommand command = accessor.getCommand();
            String dest = accessor.getDestination();

            if (StompCommand.SEND.equals(command)) {
                if (dest == null || !dest.startsWith("/app/")) {
                    throw new SecurityException("Dilarang mengirim langsung ke topic");
                }
            } else if (StompCommand.SUBSCRIBE.equals(command)) {
                Map<String, Object> session = accessor.getSessionAttributes();
                UUID userId = session == null ? null : (UUID) session.get(ATTR_USER_ID);
                if (userId == null || dest == null) {
                    throw new SecurityException("Tidak terautentikasi");
                }
                Matcher loc = LOCATION_DEST.matcher(dest);
                Matcher con = CONSENT_DEST.matcher(dest);
                if (loc.matches()) {
                    UUID ownerId = UUID.fromString(loc.group(1));
                    UUID granteeId = UUID.fromString(loc.group(2));
                    if (!granteeId.equals(userId) || !consentService.hasActiveGrant(ownerId, userId)) {
                        throw new SecurityException("Tidak punya izin memantau user ini");
                    }
                } else if (con.matches()) {
                    if (!UUID.fromString(con.group(1)).equals(userId)) {
                        throw new SecurityException("Tidak boleh subscribe channel consent orang lain");
                    }
                } else {
                    throw new SecurityException("Topic tidak dikenal");
                }
            }
            return message;
        }
    }
}
