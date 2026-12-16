package es.upm.clearaccounts.data.remote.dto;

import com.google.gson.annotations.SerializedName;

/**
 * Respuesta de GET /api/health: {"status": "ok"}.
 */
public final class HealthResponse {

    @SerializedName("status")
    private final String status;

    public HealthResponse(String status) {
        this.status = status;
    }

    /**
     * Devuelve el estado reportado por el servidor.
     */
    public String getStatus() {
        return status;
    }
}
