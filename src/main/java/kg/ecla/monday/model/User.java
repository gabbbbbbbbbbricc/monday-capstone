package kg.ecla.monday.model;

/**
 * One account. The password itself is never here or in the database, only its salted hash.
 *
 * @param keySalt a second random salt (Base64), for turning the password into the encryption key
 */
public record User(long id, String username, String passwordHash, String keySalt) {
}
