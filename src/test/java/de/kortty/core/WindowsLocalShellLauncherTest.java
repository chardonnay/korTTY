package de.kortty.core;

import org.testng.annotations.Test;

import java.util.List;

import static com.google.common.truth.Truth.assertThat;

class WindowsLocalShellLauncherTest {

    @Test
    void runasReceivesTheGitBashCommandAsOneArgument() {
        String shell = WindowsLocalShellLauncher.commandLine(
            List.of("C:\\Program Files\\Git\\bin\\bash.exe", "--login", "-i"));
        assertThat(shell).isEqualTo("\"C:\\Program Files\\Git\\bin\\bash.exe\" --login -i");

        assertThat(WindowsLocalShellLauncher.commandLine(List.of("/profile", "/user:DOMAIN\\user", shell)))
            .isEqualTo("/profile /user:DOMAIN\\user \"\\\"C:\\Program Files\\Git\\bin\\bash.exe\\\" --login -i\"");
    }

    @Test
    void launchIdentitySurvivesRuntimeCopyButIsNotPersisted() throws Exception {
        var connection = new de.kortty.model.ServerConnection();
        connection.setProtocol(de.kortty.model.ConnectionProtocol.LOCAL_SHELL);
        connection.setLocalShellIdentity(WindowsLocalShellLauncher.Identity.OTHER_USER, "DOMAIN\\test-user");
        var copy = de.kortty.model.ServerConnection.copyForAuth(connection);
        assertThat(copy.getLocalShellIdentity()).isEqualTo(WindowsLocalShellLauncher.Identity.OTHER_USER);
        assertThat(copy.getLocalShellAccount()).isEqualTo("DOMAIN\\test-user");
        var xml = new java.io.StringWriter();
        jakarta.xml.bind.JAXBContext.newInstance(de.kortty.model.ServerConnection.class)
            .createMarshaller().marshal(connection, xml);
        assertThat(xml.toString()).doesNotContain("localShellIdentity");
        assertThat(xml.toString()).doesNotContain("test-user");
    }

    @Test
    void quotesEmptyArgumentsAndTrailingBackslashes() {
        assertThat(WindowsLocalShellLauncher.quoteArgument("")).isEqualTo("\"\"");
        assertThat(WindowsLocalShellLauncher.quoteArgument("C:\\path with spaces\\"))
            .isEqualTo("\"C:\\path with spaces\\\\\"");
    }
}
