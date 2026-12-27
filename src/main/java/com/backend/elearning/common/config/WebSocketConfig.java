package com.backend.elearning.common.config;

import com.backend.elearning.common.websocket.SocketConnections;
import com.backend.elearning.common.websocket.StompErrorHandler;
import com.backend.elearning.common.websocket.StompSecurityInterceptor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketTransportRegistration;

@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    private final StompSecurityInterceptor securityInterceptor;
    private final StompErrorHandler errorHandler;
    private final SocketConnections socketConnections;
    private final TaskScheduler heartbeatScheduler;

    public WebSocketConfig(
            StompSecurityInterceptor securityInterceptor,
            StompErrorHandler errorHandler,
            SocketConnections socketConnections,
            // Lazy, because Spring creates it together with the broker that this class configures.
            @Lazy @Qualifier("messageBrokerTaskScheduler") TaskScheduler heartbeatScheduler) {
        this.securityInterceptor = securityInterceptor;
        this.errorHandler = errorHandler;
        this.socketConnections = socketConnections;
        this.heartbeatScheduler = heartbeatScheduler;
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry config) {
        // With a scheduler, the broker sends heartbeats, so a proxy does not close a quiet connection.
        config.enableSimpleBroker("/topic", "/queue").setTaskScheduler(heartbeatScheduler);
    }

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(securityInterceptor);
    }

    @Override
    public void configureWebSocketTransport(WebSocketTransportRegistration registry) {
        registry.addDecoratorFactory(socketConnections::track);
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.setErrorHandler(errorHandler);

        registry.addEndpoint("/ws") // Plain WebSocket endpoint
                .setAllowedOrigins("*"); // Allow frontend origin

        registry.addEndpoint("/sockjs/ws") // SockJS fallback endpoint
                .setAllowedOrigins("*")
                .withSockJS();
    }
}
