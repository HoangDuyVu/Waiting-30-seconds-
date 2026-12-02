package app.dung30s.config

import app.dung30s.auth.TokenCheck
import com.nimbusds.jose.jwk.source.ImmutableSecret
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.HttpMethod
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.config.http.SessionCreationPolicy
import org.springframework.security.core.GrantedAuthority
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.security.oauth2.jose.jws.MacAlgorithm
import org.springframework.security.oauth2.jwt.JwtDecoder
import org.springframework.security.oauth2.jwt.JwtEncoder
import org.springframework.security.oauth2.jwt.JwtValidators
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter
import org.springframework.security.web.SecurityFilterChain
import org.springframework.web.cors.CorsConfiguration
import org.springframework.web.cors.CorsConfigurationSource
import org.springframework.web.cors.UrlBasedCorsConfigurationSource
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec

@Configuration
class SecurityConfig(private val props: AppProperties, private val tokenCheck: TokenCheck) {
  private val key: SecretKey = SecretKeySpec(props.auth.jwtSecret.toByteArray(), "HmacSHA256")

  @Bean
  fun jwtEncoder(): JwtEncoder = NimbusJwtEncoder(ImmutableSecret(key))

  @Bean
  fun jwtDecoder(): JwtDecoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build().apply {
    // Besides expiry: a token from before the last password change, or of a deleted account, is refused.
    setJwtValidator(DelegatingOAuth2TokenValidator(JwtValidators.createDefault(), tokenCheck))
  }

  @Bean
  fun passwordEncoder(): PasswordEncoder = BCryptPasswordEncoder()

  @Bean
  fun filterChain(http: HttpSecurity): SecurityFilterChain {
    val converter = JwtAuthenticationConverter().apply {
      setJwtGrantedAuthoritiesConverter { jwt ->
        listOf<GrantedAuthority>(SimpleGrantedAuthority("ROLE_" + (jwt.getClaimAsString("role") ?: "USER")))
      }
    }
    http
      .csrf { it.disable() }
      .cors { }
      .sessionManagement { it.sessionCreationPolicy(SessionCreationPolicy.STATELESS) }
      .authorizeHttpRequests {
        it
          .requestMatchers("/api/auth/**", "/actuator/health", "/api/stats/**").permitAll()
          .requestMatchers(HttpMethod.GET, "/api/cards/**", "/api/feed", "/api/drills/scenarios", "/api/profile/questions").permitAll()
          .requestMatchers("/api/admin/**").hasRole("ADMIN")
          .requestMatchers("/api/**").authenticated()
          .anyRequest().permitAll()
      }
      .oauth2ResourceServer { rs -> rs.jwt { it.jwtAuthenticationConverter(converter) } }
    return http.build()
  }

  @Bean
  fun corsConfigurationSource(): CorsConfigurationSource {
    val cfg = CorsConfiguration().apply {
      allowedOrigins = props.corsOrigins
      allowedMethods = listOf("GET", "POST", "PUT", "DELETE", "OPTIONS")
      allowedHeaders = listOf("*")
      exposedHeaders = listOf("Content-Disposition")
    }
    return UrlBasedCorsConfigurationSource().apply { registerCorsConfiguration("/**", cfg) }
  }
}
