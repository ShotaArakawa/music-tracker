package com.portfolio.musictracker.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Spring Security 設定。
 * <ul>
 * <li>ログイン／ユーザー登録／お試しログイン／静的リソース以外は認証必須</li>
 * <li>パスワードは {@link BCryptPasswordEncoder} で照合・ハッシュ化</li>
 * <li>フォームログイン（独自ログイン画面 /login）とログアウトを有効化</li>
 * <li>CSRF 対策を有効化（フォーム・Ajax ともにトークンを送る）</li>
 * </ul>
 */
@Configuration
public class SecurityConfig {

    /** Remember Me トークンの署名鍵。本番は環境変数 REMEMBER_ME_KEY 必須（未設定なら起動失敗）。 */
    @Value("${app.security.remember-me-key}")
    private String rememberMeKey;

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http,
            UserDetailsService userDetailsService) throws Exception {
        http
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/", "/login", "/signup", "/api/health", "/demo/start",
                                "/css/**", "/js/**", "/images/**", "/webjars/**", "/favicon.ico",
                                // PWA関連（manifest / Service Worker / アイコン）は未認証で取得できるようにする
                                "/manifest.json", "/sw.js", "/icon.png",
                                // 検索エンジン向け（robots.txt / サイトマップ）
                                "/robots.txt", "/sitemap.xml")
                        .permitAll()
                        .anyRequest().authenticated())
                .formLogin(form -> form
                        .loginPage("/login")
                        .loginProcessingUrl("/login")
                        .defaultSuccessUrl("/songs", true)
                        .failureUrl("/login?error")
                        .permitAll())
                .logout(logout -> logout
                        .logoutUrl("/logout")
                        // お試しアカウントの「新規登録へ」（/logout?to=signup）は新規登録画面へ、それ以外はログイン画面へ
                        .logoutSuccessHandler((request, response, authentication) ->
                                response.sendRedirect(request.getContextPath()
                                        + ("signup".equals(request.getParameter("to")) ? "/signup" : "/login?logout")))
                        // ログアウト時は Remember Me の Cookie も明示的に削除する
                        .deleteCookies("remember-me")
                        .permitAll())
                // ログイン状態の保持（Remember Me）。
                // ハッシュ方式のトークン Cookie を発行し、ブラウザを閉じても
                // 有効期限内なら自動で再認証する。
                // key を固定することでアプリ再起動後もトークンが有効なままになる。
                .rememberMe(remember -> remember
                        .key(rememberMeKey)
                        .rememberMeParameter("remember-me")
                        .rememberMeCookieName("remember-me")
                        .tokenValiditySeconds(60 * 60 * 24 * 14) // 14日間
                        .userDetailsService(userDetailsService));
        // CSRF は Spring Security の既定（有効）のまま。
        // フォームは th:action が hidden の _csrf を付け、Ajax は共通 head の fetch ラッパーがヘッダーで送る。

        return http.build();
    }
}
