package com.flashcart.security;

import com.flashcart.auth.service.SessionService;
import com.flashcart.auth.dto.UserView;
import com.flashcart.user.repository.UserRepository;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

@RequiredArgsConstructor
public class JwtFilter extends OncePerRequestFilter {
    private final JwtService jwt;
    private final SessionService sessions;
    private final UserRepository users;

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res,
            FilterChain chain) throws ServletException, IOException {
        String header = req.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            try {
                var id = jwt.verify(header.substring(7));
                sessions.owner(id).flatMap(users::findById).filter(u -> u.isActive())
                        .ifPresent(u -> {
                            var role = new SimpleGrantedAuthority("ROLE_" + u.getRole().name());
                            var auth = new UsernamePasswordAuthenticationToken(
                                    UserView.of(u), null, List.of(role));
                            auth.setDetails(id);
                            SecurityContextHolder.getContext().setAuthentication(auth);
                        });
            } catch (JwtException | IllegalArgumentException ignored) {
                SecurityContextHolder.clearContext();
            }
        }
        chain.doFilter(req, res);
    }
}   