package com.backend.elearning.order.model;

import com.backend.elearning.common.entity.AbstractAuditEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.Check;

@Entity
@Table(name = "coupon")
@Check(name = "ck_coupon_discount_percent", constraints = "discount_percent between 1 and 100")
@AllArgsConstructor
@NoArgsConstructor
@Setter
@Getter
@Builder
public class Coupon extends AbstractAuditEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private int discountPercent;

    @Column(unique = true)
    private String code;

    private LocalDateTime startTime;
    private LocalDateTime endTime;

    /** How many orders of all students together can use the coupon. Null means no limit. */
    private Integer maxUses;

    @OneToMany(mappedBy = "coupon")
    @Builder.Default
    private List<Order> orders = new ArrayList<>();

    /** Codes are stored in this form, so that "sale20" and "SALE20" are the same code. */
    public static String normalizeCode(String code) {
        return code.strip().toUpperCase(Locale.ROOT);
    }

    public boolean isRunningAt(LocalDateTime time) {
        return !time.isBefore(startTime) && time.isBefore(endTime);
    }
}
