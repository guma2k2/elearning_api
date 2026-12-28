package com.backend.elearning.identity.model;

import com.backend.elearning.common.entity.AbstractAuditEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.ColumnDefault;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

@Entity
@Table(name = "`user`")
@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
@Builder
public class User extends AbstractAuditEntity implements MfaAccount {

    private static final LocalDate EARLIEST_BIRTH_DATE = LocalDate.of(1900, 1, 1);

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(unique = true, length = 50)
    private String email;

    private String password;

    @Column(length = 20)
    private String firstName;

    @Column(length = 20)
    private String lastName;

    @Column(length = 50)
    private String headline;

    @Enumerated(EnumType.STRING)
    private EGender gender;

    private boolean active;

    private String photo;

    private LocalDate dateOfBirth;

    // An IANA name. Null counts as UTC.
    @Column(length = 50)
    private String timezone;

    @Builder.Default
    @Column(length = 10, nullable = false)
    @ColumnDefault("'en'")
    private Locale language = Locale.ENGLISH;

    @Enumerated(EnumType.STRING)
    private ERole role;

    @Embedded
    private TotpSettings totp;

    public static boolean isBirthDateValid(int year, int month, int day) {
        try {
            LocalDate birthDate = LocalDate.of(year, month, day);
            return !birthDate.isBefore(EARLIEST_BIRTH_DATE) && !birthDate.isAfter(LocalDate.now(ZoneOffset.UTC));
        } catch (DateTimeException _) {
            return false;
        }
    }

    @Override
    public AccountRef ref() {
        return new AccountRef(AccountType.STAFF, id);
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority(role.name()));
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
