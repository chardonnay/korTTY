package de.kortty.persistence.importer;

import de.kortty.model.AuthMethod;
import org.testng.annotations.Test;
import java.nio.file.Files;
import java.io.IOException;
import static com.google.common.truth.Truth.assertThat;
import static org.testng.Assert.expectThrows;

class OpenSshConfigImporterTest {
    @Test
    void importsAliasesWithIncludesDefaultsAndSingleBastion() throws Exception {
        var dir = Files.createTempDirectory("kortty-openssh-config");
        var config = dir.resolve("config");
        var include = dir.resolve("hosts.conf");
        try {
            Files.writeString(config, """
                Include hosts.conf
                Host *
                    User default-user
                    Port 2200
                """);
            Files.writeString(include, """
                Host gateway
                    HostName gateway.example
                    User ops
                    IdentityFile "~/.ssh/jump key"
                Host app
                    HostName app.internal
                    User deploy
                    ProxyJump gateway
                    IdentityFile ~/.ssh/app
                """);
            var result = new OpenSshConfigImporter().importConnections(config);
            assertThat(result).hasSize(2);
            var app = result.get(1);
            assertThat(app.getName()).isEqualTo("app");
            assertThat(app.getHost()).isEqualTo("app.internal");
            assertThat(app.getPort()).isEqualTo(2200);
            assertThat(app.getAuthMethod()).isEqualTo(AuthMethod.PUBLIC_KEY);
            assertThat(app.getJumpServer().getHost()).isEqualTo("gateway.example");
            assertThat(app.getJumpServer().getUsername()).isEqualTo("ops");
            assertThat(app.getJumpServer().getPrivateKeyPath()).endsWith(".ssh/jump key");
        } finally {
            Files.deleteIfExists(include);
            Files.deleteIfExists(config);
            Files.deleteIfExists(dir);
        }
    }

    @Test
    void importsNestedAndExplicitProxyJumpRoutesAndAgent() throws Exception {
        var cfg = Files.createTempFile("kortty-hop-chain", ".conf");
        try {
            Files.writeString(cfg, """
                Host first
                    HostName first.example
                Host second
                    HostName second.example
                    ProxyJump first
                Host target
                    HostName target.example
                    IdentityAgent SSH_AUTH_SOCK
                    ProxyJump second
                Host explicit
                    ProxyJump first,second
                """);
            var results = new OpenSshConfigImporter().importConnections(cfg);
            for (var c : results.subList(2, 4)) {
                assertThat(c.getJumpServer().getRoute().stream().map(de.kortty.model.JumpServer::getHost).toList())
                    .containsExactly("first.example", "second.example").inOrder();
            }
            assertThat(results.get(2).getPrivateKeyPath()).isEqualTo(de.kortty.core.SystemSshAgent.OPENSSH);
            Files.writeString(cfg, "Host first\n ProxyJump second\nHost second\n ProxyJump first\n");
            expectThrows(IOException.class, () -> new OpenSshConfigImporter().importConnections(cfg));
        } finally { Files.deleteIfExists(cfg); }
    }

    @Test
    void doesNotExecuteOrSilentlyIgnoreProxyCommands() throws Exception {
        var config = Files.createTempFile("kortty-ssh-", ".conf");
        try {
            Files.writeString(config, "Host a\n ProxyCommand echo ignored\n");
            expectThrows(IOException.class, () -> new OpenSshConfigImporter().importConnections(config));
        } finally {
            Files.deleteIfExists(config);
        }
    }
}
