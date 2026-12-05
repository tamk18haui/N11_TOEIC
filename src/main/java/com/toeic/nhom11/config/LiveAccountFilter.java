package com.toeic.nhom11.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/** Verify the current account/role for session-authenticated requests before authorization. */
public final class LiveAccountFilter extends OncePerRequestFilter {
    private final JdbcTemplate db;
    public LiveAccountFilter(JdbcTemplate db){this.db=db;}
    @Override protected boolean shouldNotFilter(HttpServletRequest req){
        String p=req.getServletPath();
        return p.startsWith("/assets/")||p.startsWith("/css/")||p.startsWith("/js/")||p.startsWith("/images/")||p.startsWith("/webjars/")||p.equals("/favicon.ico");
    }
    @Override protected void doFilterInternal(HttpServletRequest req,HttpServletResponse res,FilterChain chain) throws ServletException,IOException {
        var auth=SecurityContextHolder.getContext().getAuthentication();
        var session=req.getSession(false);
        if(session!=null && auth!=null && auth.isAuthenticated() && !(auth instanceof AnonymousAuthenticationToken)){
            var roles=db.queryForList("SELECT role FROM users WHERE email=? AND status='ACTIVE'",String.class,auth.getName());
            boolean valid=roles.size()==1 && auth.getAuthorities().stream().anyMatch(a->a.getAuthority().equals("ROLE_"+roles.get(0)));
            if(!valid){
                SecurityContextHolder.clearContext();session.invalidate();
                if("XMLHttpRequest".equals(req.getHeader("X-Requested-With"))||req.getRequestURI().contains("/api/")||java.util.Objects.toString(req.getHeader("Accept"),"").contains("application/json")){
                    res.setStatus(401);res.setContentType("application/json;charset=UTF-8");res.getWriter().write("{\"message\":\"Phiên đăng nhập không còn hợp lệ.\"}");
                }else res.sendRedirect(req.getContextPath()+"/login?error");
                return;
            }
        }
        chain.doFilter(req,res);
    }
}
