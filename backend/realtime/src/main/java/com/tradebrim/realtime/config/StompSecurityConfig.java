package com.tradebrim.realtime.config;

import com.tradebrim.realtime.security.StompAuthenticationInterceptor;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.Message;
import org.springframework.messaging.simp.SimpMessageType;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.messaging.access.intercept.AuthorizationChannelInterceptor;
import org.springframework.security.messaging.access.intercept.MessageMatcherDelegatingAuthorizationManager;
import org.springframework.security.messaging.context.SecurityContextChannelInterceptor;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

@Configuration
@RequiredArgsConstructor
public class StompSecurityConfig implements WebSocketMessageBrokerConfigurer {

    private final StompAuthenticationInterceptor authentication;

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {

        AuthorizationManager<Message<?>> authorization =
            MessageMatcherDelegatingAuthorizationManager
                .builder()
                .simpTypeMatchers(SimpMessageType.CONNECT)
                .authenticated()
                .simpTypeMatchers(SimpMessageType.DISCONNECT)
                .permitAll()
                .simpTypeMatchers(SimpMessageType.UNSUBSCRIBE, SimpMessageType.HEARTBEAT)
                .authenticated()
                .simpSubscribeDestMatchers(
                    "/topic/prices/**",
                    "/user/queue/orders",
                    "/user/queue/portfolio"
                ).authenticated()
                .anyMessage().denyAll()
                .build();

        registration.interceptors(
            authentication,
            new SecurityContextChannelInterceptor(),
            new AuthorizationChannelInterceptor(authorization)
        );
    }
}