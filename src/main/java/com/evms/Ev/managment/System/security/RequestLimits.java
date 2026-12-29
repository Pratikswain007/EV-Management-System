package com.evms.Ev.managment.System.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Component
@RequiredArgsConstructor
class RequestLimits implements WebMvcConfigurer, HandlerInterceptor {
    private final JdbcClient db;
    private final TransactionTemplate transaction;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(this).addPathPatterns("/api/*/warranties/**","/api/*/warranty-claims/**",
                "/api/*/invoices/*/payments/**","/api/*/payments/**");
    }

    @Override
    public boolean preHandle(HttpServletRequest request,HttpServletResponse response,Object handler) {
        if (request.getUserPrincipal()==null || Set.of("HEAD","OPTIONS").contains(request.getMethod())) return true;
        String actor=request.getUserPrincipal().getName();
        String category=request.getRequestURI().contains("/documents/content")?"EVIDENCE":
                request.getMethod().equals("GET")?"READ":"WRITE";
        int limit=switch(category) {
            case "EVIDENCE" -> 10;
            case "WRITE" -> 30;
            default -> 180;
        };
        long minute=Math.floorDiv(System.currentTimeMillis(),60000);
        boolean allowed=Boolean.TRUE.equals(transaction.execute(status -> {
            db.sql("""
                    INSERT INTO api_request_limits VALUES(?,?,?,1)
                    ON DUPLICATE KEY UPDATE hits=hits+1
                    """).params(actor,category,minute).update();
            int hits=db.sql("SELECT hits FROM api_request_limits WHERE actor=? AND category=? AND minute_start=?")
                    .params(actor,category,minute).query(Integer.class).single();
            if (hits==limit+1)
                db.sql("INSERT INTO warranty_operations_log(actor,action_name,affected) VALUES(?,?,?)")
                        .params(actor,"LIMIT_"+category,hits).update();
            return hits<=limit;
        }));
        if (!allowed) {
            response.setStatus(429);
            response.setHeader("Retry-After",Long.toString(60-System.currentTimeMillis()/1000%60));
        }
        return allowed;
    }
}
