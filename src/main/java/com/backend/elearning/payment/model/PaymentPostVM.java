package com.backend.elearning.payment.model;

public record PaymentPostVM(

         long amount,
         String bankCode ,
         String bankTranNo ,
         String cardType ,
         String payDate,
         Long orderId
) {
}
