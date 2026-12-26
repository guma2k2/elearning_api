package com.backend.elearning;

import com.backend.elearning.common.exception.ErrorCode;
import org.junit.jupiter.api.Test;

/** The lockout covers only the password step of a login with MFA (spec 008). By default, 10 failures lock the email. */
class LoginLockoutMfaTest extends MfaApiTest {

    private static final String WRONG = "mistaken-secret";

    @Test
    void theCorrectPasswordResetsTheCountBeforeACodeIsEntered() throws Exception {
        failPassword(9);
        newChallenge(student);

        failPassword(9);

        token(verify(newChallenge(student), currentCode()));
    }

    @Test
    void aWrongCodeDoesNotCount() throws Exception {
        String challengeId = newChallenge(student);
        for (int i = 0; i < 4; i++) {
            expectError(verify(challengeId, wrongCode()), "400", ErrorCode.INVALID_CODE);
        }

        failPassword(9);
    }

    @Test
    void someoneWhoPassedThePasswordStepCanStillEnterTheCode() throws Exception {
        String challengeId = newChallenge(student);
        failPassword(9);
        expectError(sendLogin(student, WRONG), "429", ErrorCode.ACCOUNT_LOCKED);

        token(verify(challengeId, currentCode()));

        expectError(sendLogin(student), "429", ErrorCode.ACCOUNT_LOCKED);
    }

    private void failPassword(int times) throws Exception {
        for (int i = 0; i < times; i++) {
            expectError(sendLogin(student, WRONG), "400", ErrorCode.AUTH_ERROR);
        }
    }
}
