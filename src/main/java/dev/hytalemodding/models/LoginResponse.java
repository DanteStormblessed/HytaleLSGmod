package dev.hytalemodding.models;

public class LoginResponse {
    private String access_token;
    private String token_type;
    private int expires_in_seconds;
    private String expires_at;
    private Player player;

    /**
     * Sesión construida a partir del jugador activo en LSG Client (/whoami). No lleva
     * token: la API local de la app usa su propia sesión.
     */
    public static LoginResponse forAppPlayer(Player player) {
        LoginResponse response = new LoginResponse();
        response.token_type = "app";
        response.player = player;
        return response;
    }

    // Getters
    public String getAccessToken() { return access_token; }
    public String getTokenType() { return token_type; }
    public int getExpiresInSeconds() { return expires_in_seconds; }
    public String getExpiresAt() { return expires_at; }
    public Player getPlayer() { return player; }
}