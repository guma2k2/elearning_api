package com.backend.elearning.order.internal;

import com.backend.elearning.order.model.PayoutAccount;
import java.time.LocalDateTime;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface PayoutAccountRepository extends JpaRepository<PayoutAccount, Long> {

    // One statement, so two first saves at once cannot violate the primary key.
    @Transactional
    @Modifying
    @Query(value = """
            insert into payout_account (instructor_id, bank_name, account_number, account_name, updated_at)
            values (:instructorId, :bankName, :accountNumber, :accountName, :now)
            on conflict (instructor_id) do update
            set bank_name = excluded.bank_name, account_number = excluded.account_number,
                account_name = excluded.account_name, updated_at = excluded.updated_at
            """, nativeQuery = true)
    void upsert(
            @Param("instructorId") Long instructorId,
            @Param("bankName") String bankName,
            @Param("accountNumber") String accountNumber,
            @Param("accountName") String accountName,
            @Param("now") LocalDateTime now);
}
