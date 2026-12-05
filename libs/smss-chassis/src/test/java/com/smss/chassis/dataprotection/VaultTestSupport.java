package com.smss.chassis.dataprotection;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import org.testcontainers.containers.Container.ExecResult;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.images.builder.Transferable;

/**
 * A dev-mode Vault (the Compose image) loaded by platform-compose's own {@code deploy/vault/bootstrap.sh},
 * plus a token holding only the per-service policy that script writes. Shared by the test classes of
 * this package; Testcontainers' Ryuk removes it at the end of the run.
 */
final class VaultTestSupport {

    static final String IMAGE = "hashicorp/vault:2.2";
    static final String SERVICE = "chassis-test-svc";
    private static final String ROOT = "smss-test-root";
    private static final String ENV = "VAULT_ADDR=http://127.0.0.1:8200 VAULT_TOKEN=" + ROOT;

    private static GenericContainer<?> vault;
    private static String serviceToken;

    private VaultTestSupport() {
    }

    static synchronized void start() {
        if (vault != null) {
            return;
        }
        try {
            String bootstrap = Files.readString(Path.of(System.getProperty("smss.chassis.vaultBootstrap")));
            GenericContainer<?> c = new GenericContainer<>(IMAGE)
                    .withCommand("server", "-dev", "-dev-listen-address=0.0.0.0:8200")
                    .withEnv("VAULT_DEV_ROOT_TOKEN_ID", ROOT)
                    .withEnv("SKIP_SETCAP", "true")
                    .withCreateContainerCmdModifier(cmd -> cmd.getHostConfig().withMemory(128L * 1024 * 1024))
                    .withCopyToContainer(Transferable.of(bootstrap), "/smss/bootstrap.sh")
                    .withCopyToContainer(Transferable.of(SERVICE + "\n"), "/smss/services.list")
                    .withCopyToContainer(Transferable.of("test-client-secret"), "/creds/clients/" + SERVICE)
                    .withCopyToContainer(Transferable.of("test-s3-secret"), "/s3creds/" + SERVICE)
                    .withExposedPorts(8200)
                    .waitingFor(Wait.forHttp("/v1/sys/health").forPort(8200).withStartupTimeout(Duration.ofMinutes(1)));
            c.start();
            vault = c;
            // As root: the bootstrap writes each service's scoped token to <tokens>/<service>/token.
            exec("root", ENV + " SERVICE_DB_PASSWORD=x KEYCLOAK_TOKEN_URI=http://keycloak/token S3_ENDPOINT=http://s3"
                    + " sh /smss/bootstrap.sh");
            serviceToken = exec("root", "cat /tokens/" + SERVICE + "/token").strip();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    static URI address() {
        start();
        return URI.create("http://" + vault.getHost() + ":" + vault.getMappedPort(8200));
    }

    /** Token with the service policy only: encrypt, decrypt, rewrap, hmac, read shared config. */
    static String serviceToken() {
        start();
        return serviceToken;
    }

    /** What an operator does with the root token: a new version of the field-encryption key. */
    static void rotateEncryptionKey() {
        exec(ENV + " vault write -f transit/keys/smss-field-encryption/rotate");
    }

    private static String exec(String command) {
        return exec(null, command);
    }

    private static String exec(String user, String command) {
        try {
            ExecResult r = user == null ? vault.execInContainer("sh", "-c", command)
                    : vault.execInContainerWithUser(user, "sh", "-c", command);
            if (r.getExitCode() != 0) {
                throw new IllegalStateException("vault exec failed (" + r.getExitCode() + "): " + r.getStderr());
            }
            return r.getStdout();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }
}
