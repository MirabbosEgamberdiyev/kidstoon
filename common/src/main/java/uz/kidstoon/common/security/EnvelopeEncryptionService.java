package uz.kidstoon.common.security;

/**
 * Service for envelope encryption of sensitive tokens (e.g., OAuth refresh tokens,
 * payment secrets, API credentials) according to OWASP ASVS Level 2 guidelines.
 */
public interface EnvelopeEncryptionService {

    /**
     * Encrypts plaintext using an ephemeral Data Encryption Key (DEK) wrapped with
     * the active Key Encryption Key (KEK).
     *
     * @param plaintext Sensitive data to protect
     * @return Cryptographic envelope string: "enc:keyId:wrappedDek:iv:ciphertext"
     */
    String encrypt(String plaintext);

    /**
     * Decrypts an envelope string by unwrapping the DEK with the matching KEK and
     * decrypting the ciphertext.
     *
     * @param envelope Cryptographic envelope string
     * @return Original plaintext
     */
    String decrypt(String envelope);

    /**
     * Checks if the given envelope was encrypted with an older, retired KEK version
     * and should be re-encrypted with the active KEK.
     */
    boolean isRotatedKey(String envelope);
}
