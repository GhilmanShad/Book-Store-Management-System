package pk.bookstore;

import java.io.IOException;
import java.util.List;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import org.springframework.boot.ApplicationRunner;
import org.springframework.http.HttpMethod;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.*;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.beans.factory.annotation.Value;

@Configuration
class Access {
    static class Account extends User {
        final long id;
        final long credentialVersion;
        Account(long id, String name, String hash, String role, long credentialVersion) {
            super(name, hash, List.of(new SimpleGrantedAuthority("ROLE_" + role)));
            this.id = id;
            this.credentialVersion = credentialVersion;
        }
    }
    @Bean BCryptPasswordEncoder passwords() { return new BCryptPasswordEncoder(); }
    @Bean UserDetailsService users(JdbcTemplate db) {
        return name -> db.query("SELECT * FROM staff WHERE username=?", (r,i) ->
            new Account(r.getLong("id"), r.getString("username"), r.getString("password_hash"), r.getString("role"),
                r.getLong("credential_version")), name)
            .stream().findFirst().orElseThrow(() -> new UsernameNotFoundException("Unknown account"));
    }
    @Bean SecurityFilterChain security(HttpSecurity http, JdbcTemplate db) throws Exception {
        http.authorizeHttpRequests(a -> a.requestMatchers("/style.css", "/images/bookshelf.webp", "/error").permitAll()
            .requestMatchers(HttpMethod.GET, "/sales", "/sales/availability", "/sales/invoices/*", "/owner/publishers").hasAnyRole("OWNER", "EMPLOYEE")
            .requestMatchers(HttpMethod.POST, "/owner/sell", "/owner/return", "/sales/checkout", "/sales/invoices/*/return").hasAnyRole("OWNER", "EMPLOYEE")
            .requestMatchers("/owner","/owner/**").hasRole("OWNER").anyRequest().authenticated())
            .formLogin(f -> f.loginPage("/login").defaultSuccessUrl("/", true).permitAll())
            .logout(l -> l.logoutSuccessUrl("/login?logout"));
        http.addFilterBefore(new OncePerRequestFilter() {
            protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
                throws ServletException, IOException {
                var auth = SecurityContextHolder.getContext().getAuthentication();
                if (auth != null && auth.getPrincipal() instanceof Account a &&
                    db.queryForObject("SELECT COUNT(*) FROM staff WHERE id=? AND credential_version=?",
                        Integer.class, a.id, a.credentialVersion) == 0) {
                    var session = req.getSession(false);
                    if (session != null) session.invalidate();
                    SecurityContextHolder.clearContext();
                    res.sendRedirect(req.getContextPath()+"/login");
                    return;
                }
                chain.doFilter(req,res);
            }
        }, AuthorizationFilter.class);
        return http.build();
    }
    @Bean ApplicationRunner owner(JdbcTemplate db, BCryptPasswordEncoder encoder,
        @Value("${BOOKSTORE_OWNER_PASSWORD:}") String password) {
        return args -> {
            if (db.queryForObject("SELECT COUNT(*) FROM staff WHERE role='OWNER'", Integer.class) == 0) {
                if (!Rules.validPassword(password))
                    throw new IllegalStateException("Set BOOKSTORE_OWNER_PASSWORD (12 or more characters, at most 72 UTF-8 bytes) for first launch.");
                db.update("INSERT INTO staff(username,full_name,password_hash,role) VALUES(?,?,?,'OWNER')",
                    "owner","Store owner",encoder.encode(password));
            }
        };
    }
}
