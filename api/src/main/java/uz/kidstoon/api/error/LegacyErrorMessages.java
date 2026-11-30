package uz.kidstoon.api.error;

import uz.kidstoon.common.i18n.Messages;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Translates the free-form English (and a few Uzbek) detail strings that services throw inside
 * {@code KidsToonException} into the request locale, so that clients never see a hard-coded language.
 * New code should prefer {@code KidsToonException.localized(code, key, args)}; this catalog keeps the
 * existing throw sites localized without touching each of them.
 * <p>
 * Technical failures that embed provider/internal details (e.g. "Upload failed: ...") are intentionally not
 * mapped: the handler falls back to the localized {@code ErrorCode} message and logs the original detail.
 */
public final class LegacyErrorMessages {

    private static final Map<String, String> EXACT = new LinkedHashMap<>();
    private static final Map<String, String> ENTITIES = new LinkedHashMap<>();
    private static final List<PrefixRule> PREFIXES = List.of(
            new PrefixRule("Script validation failed: ", "error.script.validationFailed"),
            new PrefixRule("Script not found for job: ", "error.job.scriptNotFoundForJob"),
            new PrefixRule("Final render video not found for job: ", "error.job.finalRenderNotFound"),
            new PrefixRule("Credit account not found for tenant: ", "error.credit.accountNotFound"),
            new PrefixRule("User is not a member of tenant ", "error.tenant.notMember")
    );
    private static final Pattern NOT_FOUND = Pattern.compile("^(.+?) not found(?:: (.+))?$");

    private record PrefixRule(String prefix, String key) {
    }

    static {
        EXACT.put("User with email already exists", "error.user.emailExists");
        EXACT.put("Generated script is not valid JSON", "error.script.invalidJson");
        EXACT.put("imageBase64 is not valid Base64", "error.image.invalidBase64");
        EXACT.put("Decoded image payload is empty", "error.image.emptyPayload");
        EXACT.put("Either planCode or creditsAmount is required", "error.billing.planOrCreditsRequired");
        EXACT.put("Tenant context required", "error.auth.tenantContextRequired");
        EXACT.put("User authentication required", "error.auth.authenticationRequired");
        EXACT.put("User must be authenticated", "error.auth.authenticationRequired");
        EXACT.put("Target is already published", "error.target.alreadyPublished");
        EXACT.put("Cannot reschedule an already published target", "error.target.cannotReschedule");
        EXACT.put("One or more characters not found", "error.job.charactersNotFound");
        EXACT.put("One or more YouTube channels not found", "error.job.channelsNotFound");
        EXACT.put("Only FAILED jobs can be retried", "error.job.onlyFailedRetry");
        EXACT.put("Mandatory audit reason required (min 5 chars)", "error.staff.auditReasonMin");
        EXACT.put("Mandatory audit reason required for impersonation", "error.staff.auditReasonImpersonation");
        EXACT.put("Authenticated staff context required", "error.staff.contextRequired");
        EXACT.put("Action must be APPROVE or REJECT", "error.takedown.invalidAction");
        EXACT.put("Staff account is disabled or suspended", "error.staff.disabled");
        EXACT.put("Staff account is suspended", "error.staff.suspended");
        EXACT.put("Account is not active", "error.account.notActive");
        EXACT.put("User account is not active", "error.account.notActive");
        EXACT.put("Tenant account is not active", "error.tenant.notActive");
        EXACT.put("Tenant membership no longer exists", "error.tenant.membershipGone");
        EXACT.put("User does not have an active tenant membership", "error.tenant.noMembership");
        EXACT.put("Staff enrollment must be completed before sign-in", "error.staff.enrollmentRequired");
        EXACT.put("Only tenant owners and admins can invite new members", "error.tenant.inviteForbidden");
        EXACT.put("Only SUPERADMIN or SUPPORT staff may impersonate tenants", "error.staff.impersonateForbidden");
        EXACT.put("MFA is not properly configured for this account", "error.mfa.notConfigured");
        EXACT.put("Invalid MFA token realm", "error.auth.invalidTicket");
        EXACT.put("Invalid staff enrollment ticket realm", "error.auth.invalidTicket");
        EXACT.put("Invalid staff MFA ticket realm", "error.auth.invalidTicket");
        EXACT.put("Invalid staff credentials", "error.auth.invalidStaffCredentials");
        EXACT.put("Invalid email or password", "error.auth.invalidCredentials");
        EXACT.put("Invalid 2FA verification code", "error.mfa.invalidCode");
        EXACT.put("Invalid 2FA code", "error.mfa.invalidCode");
        EXACT.put("Verification code is incorrect", "error.mfa.invalidCode");
        EXACT.put("Invalid 2FA code or recovery code", "error.mfa.invalidCodeOrRecovery");
        EXACT.put("Terms of Service must be accepted to create an account.", "error.signup.termsRequired");
        EXACT.put("Creators must be at least 18 years of age. Kids are viewers and may not create accounts.",
                "error.signup.minAge");
        EXACT.put("Unable to create account with the provided details", "error.signup.unableToCreate");
        EXACT.put("Staff user already exists with this email", "error.staff.alreadyExists");
        EXACT.put("Staff MFA enrollment secret is missing", "error.staff.mfaSecretMissing");
        EXACT.put("MFA setup has not been initiated", "error.mfa.notInitiated");
        EXACT.put("New staff password must be at least 16 characters", "error.staff.passwordTooShort");
        EXACT.put("New password must differ from temporary password", "error.staff.passwordSameAsTemp");
        EXACT.put("Prompt must not be empty", "error.ai.promptEmpty");
        EXACT.put("Image bytes must not be empty for Vision QC", "error.ai.imageEmpty");
        EXACT.put("Promo code cannot be empty", "error.promo.empty");
        EXACT.put("Promo-kod mavjud emas yoki faol emas", "error.promo.invalid");
        EXACT.put("Promo-kod muddati o‘tgan", "error.promo.expired");
        EXACT.put("Promo-kod limitlari to‘liq ishlatilgan", "error.promo.exhausted");
        EXACT.put("Ushbu qurilmadan ushbu promo-kod allaqachon ishlatilgan", "error.promo.deviceUsed");
        EXACT.put("Ushbu promo-kod hisobingizda allaqachon ishlatilgan", "error.promo.alreadyUsed");
        EXACT.put("Thumbnail image exceeds 2 MB", "error.youtube.thumbnailTooLarge");
        EXACT.put("Video not found on YouTube", "error.youtube.videoNotFound");
        EXACT.put("Target does not have a YouTube Video ID", "error.youtube.noVideoId");
        EXACT.put("Daily YouTube upload limit reached for tenant plan", "error.youtube.dailyLimit");
        EXACT.put("YouTube title must be 1..100 characters", "error.youtube.titleLength");
        EXACT.put("YouTube tags exceed 500 characters total", "error.youtube.tagsLength");
        EXACT.put("YouTube description exceeds 5000 characters", "error.youtube.descriptionLength");
        EXACT.put("COPPA compliance requires madeForKids=true", "error.youtube.coppa");
        EXACT.put("No OAuth token record found", "error.youtube.noOauthToken");
        EXACT.put("Tenant monthly budget exceeded", "error.budget.monthly");
        EXACT.put("Tenant daily budget exceeded", "error.budget.daily");

        ENTITIES.put("Job", "entity.job");
        ENTITIES.put("Tenant", "entity.tenant");
        ENTITIES.put("User", "entity.user");
        ENTITIES.put("Channel", "entity.channel");
        ENTITIES.put("Series", "entity.series");
        ENTITIES.put("Style preset", "entity.stylePreset");
        ENTITIES.put("Character", "entity.character");
        ENTITIES.put("Reference asset", "entity.referenceAsset");
        ENTITIES.put("Asset", "entity.asset");
        ENTITIES.put("Invoice", "entity.invoice");
        ENTITIES.put("Plan", "entity.plan");
        ENTITIES.put("Account", "entity.account");
        ENTITIES.put("Distribution target", "entity.distributionTarget");
        ENTITIES.put("Target", "entity.target");
        ENTITIES.put("Comment", "entity.comment");
        ENTITIES.put("Staff user", "entity.staffUser");
        ENTITIES.put("Stage run", "entity.stageRun");
        ENTITIES.put("Payment order", "entity.paymentOrder");
        ENTITIES.put("Takedown request", "entity.takedownRequest");
        ENTITIES.put("Script", "entity.script");
        ENTITIES.put("Notification", "entity.notification");
        ENTITIES.put("Credit account", "entity.creditAccount");
        ENTITIES.put("Target tenant", "entity.targetTenant");
    }

    private LegacyErrorMessages() {
    }

    /** Returns the localized text for a known legacy detail string, or null when it is not in the catalog. */
    public static String translate(String detail, String locale) {
        if (detail == null || detail.isBlank()) {
            return null;
        }
        String key = EXACT.get(detail);
        if (key != null) {
            return Messages.get(locale, key);
        }
        for (PrefixRule rule : PREFIXES) {
            if (detail.startsWith(rule.prefix())) {
                return Messages.get(locale, rule.key(), detail.substring(rule.prefix().length()));
            }
        }
        Matcher m = NOT_FOUND.matcher(detail);
        if (m.matches() && ENTITIES.containsKey(m.group(1))) {
            String entity = Messages.get(locale, ENTITIES.get(m.group(1)));
            return m.group(2) == null
                    ? Messages.get(locale, "error.notFound", entity)
                    : Messages.get(locale, "error.notFoundId", entity, m.group(2));
        }
        return null;
    }
}
