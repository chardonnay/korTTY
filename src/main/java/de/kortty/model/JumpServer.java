package de.kortty.model;

import de.kortty.model.AuthMethod;

import jakarta.xml.bind.annotation.*;

/**
 * Represents a jump server (bastion host) configuration for SSH hopping.
 */
@XmlRootElement(name = "jumpServer")
@XmlAccessorType(XmlAccessType.FIELD)
public class JumpServer {
    
    @XmlElement
    private boolean enabled = false;
    
    @XmlElement
    private String host;
    
    @XmlElement
    private int port = 22;
    
    @XmlElement
    private String username;
    
    @XmlElement
    private String encryptedPassword;
    
    @XmlElement
    private String privateKeyPath;

    @XmlElement
    private String encryptedKeyPassphrase;
    
    @XmlElement
    private AuthMethod authMethod = AuthMethod.PASSWORD;
    
    @XmlElement
    private String autoCommand;  // Command to execute after jump (e.g., "ssh user@final-host")

    /** Subsequent bastions, in order. The first hop remains in the legacy fields. */
    @XmlElementWrapper(name = "additionalHops")
    @XmlElement(name = "hop")
    private java.util.List<JumpServer> additionalHops = new java.util.ArrayList<>();

    public static final int MAX_HOPS = 8;

    public java.util.List<JumpServer> getAdditionalHops() {
        return additionalHops == null ? java.util.List.of() : java.util.List.copyOf(additionalHops);
    }

    public void setAdditionalHops(java.util.List<JumpServer> hops) {
        if (hops.size() >= MAX_HOPS || hops.stream().anyMatch(hop -> hop == null || hop == this)) {
            throw new IllegalArgumentException("Invalid jump route.");
        }
        additionalHops = new java.util.ArrayList<>(hops);
    }

    /** All configured hops, including when the route is disabled. */
    public java.util.List<JumpServer> getRoute() {
        java.util.List<JumpServer> route = new java.util.ArrayList<>();
        route.add(this);
        route.addAll(getAdditionalHops());
        return java.util.List.copyOf(route);
    }

    public JumpServer copyHop() {
        JumpServer copy = new JumpServer(host, port, username);
        copy.enabled = enabled;
        copy.encryptedPassword = encryptedPassword;
        copy.privateKeyPath = privateKeyPath;
        copy.encryptedKeyPassphrase = encryptedKeyPassphrase;
        copy.authMethod = authMethod;
        copy.autoCommand = autoCommand;
        return copy;
    }

    public String getRouteDisplayName() {
        return getRoute().stream().map(JumpServer::getDisplayName)
            .collect(java.util.stream.Collectors.joining(" → "));
    }

    
    public JumpServer() {
    }
    
    public JumpServer(String host, int port, String username) {
        this.host = host;
        this.port = port;
        this.username = username;
    }
    
    // Getters and Setters
    
    public boolean isEnabled() {
        return enabled;
    }
    
    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }
    
    public String getHost() {
        return host;
    }
    
    public void setHost(String host) {
        this.host = host;
    }
    
    public int getPort() {
        return port;
    }
    
    public void setPort(int port) {
        this.port = port;
    }
    
    public String getUsername() {
        return username;
    }
    
    public void setUsername(String username) {
        this.username = username;
    }
    
    public String getEncryptedPassword() {
        return encryptedPassword;
    }
    
    public void setEncryptedPassword(String encryptedPassword) {
        this.encryptedPassword = encryptedPassword;
    }
    
    public String getEncryptedKeyPassphrase() { return encryptedKeyPassphrase; }

    public void setEncryptedKeyPassphrase(String value) { encryptedKeyPassphrase = value; }

    public String getPrivateKeyPath() {
        return privateKeyPath;
    }
    
    public void setPrivateKeyPath(String privateKeyPath) {
        this.privateKeyPath = privateKeyPath;
    }
    
    public AuthMethod getAuthMethod() {
        return authMethod;
    }
    
    public void setAuthMethod(AuthMethod authMethod) {
        this.authMethod = authMethod;
    }
    
    public String getAutoCommand() {
        return autoCommand;
    }
    
    public void setAutoCommand(String autoCommand) {
        this.autoCommand = autoCommand;
    }
    
    public String getDisplayName() {
        return username + "@" + host + ":" + port;
    }
    
    @Override
    public String toString() {
        return getDisplayName();
    }
}
