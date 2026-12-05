package com.smss.chassis.idempotency;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import java.util.Arrays;
import java.util.Objects;

/** A response kept for Idempotency-Key replay: status, content type and body bytes. */
@Api(stability = Stability.STABLE, since = "0.1.0")
public record StoredResponse(int status, String contentType, byte[] body) {

    public StoredResponse {
        Objects.requireNonNull(body, "body");
        body = body.clone();
    }

    @Override
    public byte[] body() {
        return body.clone();
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof StoredResponse r && status == r.status
                && Objects.equals(contentType, r.contentType) && Arrays.equals(body, r.body);
    }

    @Override
    public int hashCode() {
        return Objects.hash(status, contentType) * 31 + Arrays.hashCode(body);
    }

    @Override
    public String toString() {
        return "StoredResponse[status=" + status + ", contentType=" + contentType + ", body=" + body.length + " bytes]";
    }
}
