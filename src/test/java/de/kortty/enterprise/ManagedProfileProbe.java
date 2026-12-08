package de.kortty.enterprise;

import de.kortty.model.JumpServer;
import de.kortty.policy.*;

import java.nio.file.*;
import java.util.*;

/** Invoked by the server's local browser verification against a real scheduled publication. */
public final class ManagedProfileProbe {
    public static void main(String[] args) throws Exception {
        Path home = Path.of(args[0]);
        System.setProperty("user.home", home.toString());
        System.setProperty("kortty.enterprise.trust", home.resolve("trust.properties").toString());
        PolicyManager.initialize();
        if (Files.isRegularFile(home.resolve("update-check"))) {
            var gate = new EnterpriseUpdateGate();
            gate.refresh();
            String result =
                    gate.blocked() ? "blocked" : gate.pending() == null ? "current" : "grace";
            if (!result.equals(Files.readString(home.resolve("update-check")).strip()))
                throw new AssertionError("Unexpected update admission: " + result);
            if (!result.equals("current") && gate.pending() == null)
                throw new AssertionError("Missing verified rule");
            System.out.println("Verified managed update admission: " + result);
            return;
        }
        checkCatalog(home.resolve("catalog.json"));
        var client = new EnterpriseClient();
        long deadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(75);
        while (true) {
            client.sync();
            if (!PolicyManager.effective().fileTransferAllowed()
                    && ServerAccessPolicy.isAllowed(
                            ManagedProfilesTest.connection("bastion.br.enterprise.example"))) break;
            if (System.nanoTime() > deadline)
                throw new AssertionError("Scheduled profile was not activated");
            Thread.sleep(500);
        }
        var blocked = ManagedProfilesTest.connection("outside.example");
        if (ServerAccessPolicy.isAllowed(blocked))
            throw new AssertionError("Unassigned server allowed");
        var via = ManagedProfilesTest.connection("bastion.br.enterprise.example");
        var jump = new JumpServer("outside.example", 22, "demo");
        jump.setEnabled(true);
        via.setJumpServer(jump);
        if (ServerAccessPolicy.isAllowed(via))
            throw new AssertionError("Unassigned jump server allowed");
        PolicyManager.initialize();
        if (ServerAccessPolicy.isAllowed(blocked)
                || PolicyManager.effective().fileTransferAllowed())
            throw new AssertionError("Managed policy lost on restart");
        if (!PolicyManager.effective().telemetryAllowed())
            throw new AssertionError("Test profile should allow model usage reporting");
        var usedProfile = new de.kortty.model.AiProfile();
        usedProfile.setModel("example/managed-model");
        EnterpriseModelUsage.record(usedProfile);
        client.sync();
        System.out.println("Scheduled rule profile applied and acknowledged by the Java client.");
    }

    private static void checkCatalog(Path path) throws Exception {
        var entries =
                com.google.gson.JsonParser.parseString(Files.readString(path)).getAsJsonArray();
        for (var element : entries) {
            var entry = element.getAsJsonObject();
            String key = entry.get("key").getAsString(), type = entry.get("type").getAsString();
            if (key.equals("servers")) continue;
            var tokens = new ArrayList<String>();
            if (type.equals("integer") || type.equals("cap")) {
                tokens.add(entry.get("min").getAsString());
                tokens.add(entry.get("max").getAsString());
            } else
                for (var choice : entry.getAsJsonArray("choices"))
                    tokens.add(type.equals("boolean") ? choice.getAsString() : choice.toString());
            for (String token : tokens) {
                var result =
                        PolicyLoader.loadManaged(
                                "[meta]\nschema-version = 1\n[[rule]]\n"
                                        + key
                                        + " = "
                                        + token
                                        + "\n");
                if (!result.isValid() || !result.warnings().isEmpty())
                    throw new AssertionError(
                            key + " " + token + " " + result.errors() + result.warnings());
            }
        }
    }

    private ManagedProfileProbe() {}
}
