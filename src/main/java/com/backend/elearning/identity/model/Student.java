package com.backend.elearning.identity.model;

import com.backend.elearning.common.entity.AbstractAuditEntity;
import com.backend.elearning.common.security.TokenStampedUser;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collection;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.ColumnDefault;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

@Entity
@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
@Builder
@Table(name = "student")
public class Student extends AbstractAuditEntity implements TokenStampedUser {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(unique = true, length = 50)
    private String email;

    @Column(nullable = false)
    private String password;

    @Column(length = 20)
    private String firstName;

    @Column(length = 20)
    private String lastName;

    @Enumerated(EnumType.STRING)
    private EGender gender;

    private boolean active;

    private String photo;

    private LocalDate dateOfBirth;

    // Tells an account that was never verified from one an admin deactivated.
    @Column(nullable = false)
    @ColumnDefault("true")
    private boolean emailVerified;

    @Column(nullable = false)
    @ColumnDefault("0")
    private int tokenVersion;

    /** Tokens issued before this call stop working once the change is saved. */
    public void endLogins() {
        tokenVersion++;
    }

    // The id keeps an old token from matching another student who later registers the same email.
    @Override
    public String getTokenStamp() {
        return id + ":" + tokenVersion;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return Arrays.asList(new SimpleGrantedAuthority(ERole.ROLE_STUDENT.name()));
    }

    @Override
    public String getUsername() {
        return email;
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return true;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return active;
    }
}
