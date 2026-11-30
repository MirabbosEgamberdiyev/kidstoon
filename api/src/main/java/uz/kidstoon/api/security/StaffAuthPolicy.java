package uz.kidstoon.api.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Staff sign-in policy. TOTP is mandatory unless {@code kidstoon.security.staff-mfa-required=false},
 * which StartupSecretsValidator permits ONLY in local/test profiles.
 */
@Component
public class StaffAuthPolicy {

    private final boolean mfaRequired;

    public StaffAuthPolicy(@Value("${kidstoon.security.staff-mfa-required:true}") boolean mfaRequired) {
        this.mfaRequired = mfaRequired;
    }

    public boolean isMfaRequired() {
        return mfaRequired;
    }
}
