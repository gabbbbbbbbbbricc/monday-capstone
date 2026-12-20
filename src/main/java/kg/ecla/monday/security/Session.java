package kg.ecla.monday.security;

import kg.ecla.monday.model.User;

/** Who is logged in, and the key to their data. Exists only between login and logout. */
public record Session(User user, Crypto crypto) {
}
