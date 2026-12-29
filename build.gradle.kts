plugins {
    id("java")
    id("application")
    id("org.openjfx.javafxplugin") version "0.1.0"
}

import org.gradle.jvm.toolchain.JvmVendorSpec
import org.gradle.api.artifacts.component.ModuleComponentIdentifier
import java.io.StringReader
import java.net.URI
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.security.KeyFactory
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import java.util.Properties
import java.util.concurrent.TimeUnit
import java.time.Duration
import java.util.zip.ZipFile

group = "de.kortty"
// The korTTY application version — unrelated to llamaCppTag/llamaRuntimeRevision below,
// which version the bundled llama.cpp runtime independently.
version = "2.31.0"

// Resolved JDK major for this build. Native release packaging defaults to 25;
// the property remains available for explicit compatibility builds. Hoisted to
// top level so the jdk.jsobject wiring below can branch on it.
val korttyJavaVersion = (findProperty("kortty.javaVersion") as String?)?.toIntOrNull() ?: 25

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(korttyJavaVersion))
        // Explicitly avoid IBM_SEMERU which is not supported in Gradle 9.2.1
        vendor.set(JvmVendorSpec.ADOPTIUM)
    }
}

repositories {
    mavenLocal()
    mavenCentral()
    // JetBrains repository for pty4j and its dependencies
    maven {
        url = uri("https://packages.jetbrains.team/maven/p/ij/intellij-dependencies")
    }
}

val osName = System.getProperty("os.name").lowercase()
val isWindows = osName.contains("windows")
val isMac = osName.contains("mac")
val isLinux = osName.contains("linux")

// llama.cpp is deliberately source-pinned. Runtime packages are built separately from the
// application installer and are installed below ~/.kortty/llm/runtime at run time. The pin itself
// lives in gradle/llama-cpp-pins.properties rather than here so llama-runtime.yml can tell a pin
// bump from an unrelated build change: editing anything else in this file runs a single-leg smoke
// instead of the ten-way runtime matrix. Keep the tag, full commit and GitHub source-archive digest
// in lockstep; downloadLlamaCppSource fails closed on any upstream/archive mismatch.
val llamaCppPinPath = "gradle/llama-cpp-pins.properties"
val llamaCppPinFile = layout.projectDirectory.file(llamaCppPinPath)
val llamaCppPinProperties = Properties().apply {
    val text = providers.fileContents(llamaCppPinFile).asText.orNull
        ?: throw GradleException("$llamaCppPinPath is missing; the llama.cpp pin cannot be resolved.")
    load(StringReader(text))
}
fun llamaCppPin(key: String): String =
    llamaCppPinProperties.getProperty(key)?.trim()?.takeIf { it.isNotEmpty() }
        ?: throw GradleException("$llamaCppPinPath has no \"$key\" entry.")
val llamaCppTag = llamaCppPin("tag")
val llamaCppCommit = llamaCppPin("commit")
val llamaCppSourceSha256 = llamaCppPin("sourceSha256")
// Every llama.cpp pin korTTY has shipped: tag -> (upstream commit, source archive SHA-256), stored
// as `pin.<tag> = <commit>:<sha256>` rows in the same file. verifyLlamaCppPin looks the ACTIVE tag
// up here and fails when the row is missing or disagrees with the three values above. A table
// lookup has no "unless the tag changed" escape hatch, unlike the
// `check(tag != "bNNNN" || commit.startsWith(...))` guard it replaces — that form silently
// switched itself off on the b10025 -> b10069 bump by making its left disjunct true, and would
// have done so again on the next one.
val llamaCppKnownPins: Map<String, Pair<String, String>> =
    llamaCppPinProperties.stringPropertyNames()
        .filter { it.startsWith("pin.") }
        .associate { name ->
            val row = llamaCppPinProperties.getProperty(name).trim().split(":")
            if (row.size != 2) {
                throw GradleException("$llamaCppPinPath: \"$name\" must read <commit>:<sha256>.")
            }
            name.removePrefix("pin.") to (row[0].trim() to row[1].trim())
        }
val llamaRuntimeRevision = "kortty2"
val llamaRuntimeApiContractVersion = 1
val llamaRuntimeId = "llama-$llamaCppTag-$llamaRuntimeRevision"
val llamaRuntimeIndexUrl =
    "https://github.com/chardonnay/kortty-llama-runtimes/releases/latest/download/runtime-index-v1.json"
val llamaRuntimeSignatureUrl =
    "https://github.com/chardonnay/kortty-llama-runtimes/releases/latest/download/runtime-index-v1.sig"

// The MLX channel is published from the same repository and its cumulative index is signed with the
// same Ed25519 release key as the llama.cpp channel. Every promotion of either channel creates a new
// immutable release marked latest that carries both signed indexes, so both resolve through
// releases/latest. The rolling `mlx-stable` release is the legacy pointer older builds still read;
// it is used only when the latest release predates the combined layout and carries no MLX index.
val mlxRuntimeIndexUrl =
    "https://github.com/chardonnay/kortty-llama-runtimes/releases/latest/download/mlx-runtime-index-v1.json"
val mlxRuntimeSignatureUrl =
    "https://github.com/chardonnay/kortty-llama-runtimes/releases/latest/download/mlx-runtime-index-v1.sig"
val mlxLegacyRuntimeIndexUrl =
    "https://github.com/chardonnay/kortty-llama-runtimes/releases/download/mlx-stable/mlx-runtime-index-v1.json"
val mlxLegacyRuntimeSignatureUrl =
    "https://github.com/chardonnay/kortty-llama-runtimes/releases/download/mlx-stable/mlx-runtime-index-v1.sig"

// The Ed25519 public trust root is intentionally tracked so local and packaged builds verify the
// same signed runtime channel. It is public, auditable material; the private signing key must never
// enter this repository. CI may inject the public key redundantly, but an override must match the
// pinned file exactly so a compromised build environment cannot silently replace the trust root.
val llamaRuntimePublicKeyFile = layout.projectDirectory.file("config/trust/llama-runtime-ed25519-public.pem")
val pinnedLlamaRuntimePublicKey = providers.fileContents(llamaRuntimePublicKeyFile).asText.map { it.trim() }
val llamaRuntimePublicKeyOverride = providers.gradleProperty("kortty.llamaRuntimePublicKey")
    .orElse(providers.environmentVariable("KORTTY_LLAMA_RUNTIME_PUBLIC_KEY"))
val llamaRuntimePublicKey = llamaRuntimePublicKeyOverride.orElse(pinnedLlamaRuntimePublicKey)
val generatedLlamaRuntimeConfigDirectory = layout.buildDirectory.dir("generated/llama-runtime-config")
val generateLlamaRuntimeReleaseConfig = tasks.register("generateLlamaRuntimeReleaseConfig") {
    val outputFile = generatedLlamaRuntimeConfigDirectory.map {
        it.file("de/kortty/ai/runtimeupdate/llama-runtime-release.properties")
    }
    inputs.property("runtimeId", llamaRuntimeId)
    inputs.property("tag", llamaCppTag)
    inputs.property("commit", llamaCppCommit)
    inputs.property("apiContractVersion", llamaRuntimeApiContractVersion)
    inputs.property("indexUrl", llamaRuntimeIndexUrl)
    inputs.property("signatureUrl", llamaRuntimeSignatureUrl)
    inputs.property("mlxIndexUrl", mlxRuntimeIndexUrl)
    inputs.property("mlxSignatureUrl", mlxRuntimeSignatureUrl)
    inputs.property("mlxLegacyIndexUrl", mlxLegacyRuntimeIndexUrl)
    inputs.property("mlxLegacySignatureUrl", mlxLegacyRuntimeSignatureUrl)
    inputs.property("publicKey", llamaRuntimePublicKey.orElse(""))
    inputs.file(llamaRuntimePublicKeyFile)
    outputs.file(outputFile)
    doLast {
        val configuredKey = llamaRuntimePublicKey.orNull?.trim().orEmpty()
        val pinnedKey = pinnedLlamaRuntimePublicKey.get().trim()
        fun normalizedPublicKey(value: String): String = value
            .replace("-----BEGIN PUBLIC KEY-----", "")
            .replace("-----END PUBLIC KEY-----", "")
            .replace(Regex("\\s+"), "")
        if (configuredKey.contains("PRIVATE KEY", ignoreCase = true)) {
            throw GradleException("kortty.llamaRuntimePublicKey must contain an Ed25519 public key, never a private key.")
        }
        if (configuredKey.isEmpty()) {
            throw GradleException("The pinned llama.cpp runtime Ed25519 public key is missing.")
        }
        if (llamaRuntimePublicKeyOverride.isPresent
            && normalizedPublicKey(configuredKey) != normalizedPublicKey(pinnedKey)) {
            throw GradleException(
                "The injected llama.cpp runtime public key does not match config/trust/llama-runtime-ed25519-public.pem."
            )
        }
        try {
            val decoded = Base64.getDecoder().decode(normalizedPublicKey(configuredKey))
            KeyFactory.getInstance("Ed25519").generatePublic(X509EncodedKeySpec(decoded))
        } catch (error: Exception) {
            throw GradleException("kortty.llamaRuntimePublicKey is not a valid X.509 Ed25519 public key.", error)
        }
        fun propertyValue(value: String): String = value
            .replace("\\", "\\\\")
            .replace("\r", "")
            .replace("\n", "\\n")
        val content = buildString {
            appendLine("baseline.runtimeId=${propertyValue(llamaRuntimeId)}")
            appendLine("baseline.tag=${propertyValue(llamaCppTag)}")
            appendLine("baseline.commit=${propertyValue(llamaCppCommit)}")
            appendLine("baseline.apiContractVersion=$llamaRuntimeApiContractVersion")
            appendLine("stable.indexUrl=${propertyValue(llamaRuntimeIndexUrl)}")
            appendLine("stable.signatureUrl=${propertyValue(llamaRuntimeSignatureUrl)}")
            appendLine("mlx.stable.index.uri=${propertyValue(mlxRuntimeIndexUrl)}")
            appendLine("mlx.stable.signature.uri=${propertyValue(mlxRuntimeSignatureUrl)}")
            appendLine("mlx.legacy.index.uri=${propertyValue(mlxLegacyRuntimeIndexUrl)}")
            appendLine("mlx.legacy.signature.uri=${propertyValue(mlxLegacyRuntimeSignatureUrl)}")
            appendLine("trust.ed25519PublicKey=${propertyValue(configuredKey)}")
        }
        val file = outputFile.get().asFile.toPath()
        Files.createDirectories(file.parent)
        Files.writeString(file, content)
    }
}

// Model recommendations and prompt-family mappings use a separate signed release channel and
// trust root from the native runtime index. Local/dev builds without this public key stay fully
// functional on the built-in bootstrap catalog, but never construct the remote catalog client.
val aiCatalogUrl =
    "https://github.com/chardonnay/kortty-ai-catalog/releases/latest/download/model-prompt-catalog-v1.json"
val aiCatalogSignatureUrl =
    "https://github.com/chardonnay/kortty-ai-catalog/releases/latest/download/model-prompt-catalog-v1.sig"
val aiCatalogPublicKey = providers.gradleProperty("kortty.aiCatalogPublicKey")
    .orElse(providers.environmentVariable("KORTTY_AI_CATALOG_PUBLIC_KEY"))
val generatedAiCatalogConfigDirectory = layout.buildDirectory.dir("generated/ai-catalog-config")
val generateAiCatalogReleaseConfig = tasks.register("generateAiCatalogReleaseConfig") {
    val outputFile = generatedAiCatalogConfigDirectory.map {
        it.file("de/kortty/ai/catalog/ai-catalog-release.properties")
    }
    inputs.property("catalogUrl", aiCatalogUrl)
    inputs.property("signatureUrl", aiCatalogSignatureUrl)
    inputs.property("publicKey", aiCatalogPublicKey.orElse(""))
    outputs.file(outputFile)
    doLast {
        val configuredKey = aiCatalogPublicKey.orNull?.trim().orEmpty()
        if (configuredKey.contains("PRIVATE KEY", ignoreCase = true)) {
            throw GradleException("kortty.aiCatalogPublicKey must contain an Ed25519 public key, never a private key.")
        }
        if (configuredKey.isNotEmpty()) {
            try {
                val encoded = configuredKey
                    .replace("-----BEGIN PUBLIC KEY-----", "")
                    .replace("-----END PUBLIC KEY-----", "")
                    .replace(Regex("\\s+"), "")
                val decoded = Base64.getDecoder().decode(encoded)
                KeyFactory.getInstance("Ed25519").generatePublic(X509EncodedKeySpec(decoded))
            } catch (error: Exception) {
                throw GradleException("kortty.aiCatalogPublicKey is not a valid X.509 Ed25519 public key.", error)
            }
        }
        fun propertyValue(value: String): String = value
            .replace("\\", "\\\\")
            .replace("\r", "")
            .replace("\n", "\\n")
        val content = buildString {
            appendLine("stable.catalogUrl=${propertyValue(aiCatalogUrl)}")
            appendLine("stable.signatureUrl=${propertyValue(aiCatalogSignatureUrl)}")
            if (configuredKey.isNotEmpty()) {
                appendLine("trust.ed25519PublicKey=${propertyValue(configuredKey)}")
            }
        }
        val file = outputFile.get().asFile.toPath()
        Files.createDirectories(file.parent)
        Files.writeString(file, content)
    }
}

sourceSets.named("main") {
    resources.srcDir(generatedLlamaRuntimeConfigDirectory)
    resources.srcDir(generatedAiCatalogConfigDirectory)
}

// Packaging must use the same JDK generation as compilation. Calling the bare
// `jpackage` from PATH is not reproducible and breaks as soon as a newer system
// JDK removes a module that the selected application toolchain still provides
// (for example jdk.jsobject in JDK 26).
val packagingJavaLauncher = javaToolchains.launcherFor {
    languageVersion.set(JavaLanguageVersion.of(korttyJavaVersion))
    vendor.set(JvmVendorSpec.ADOPTIUM)
}
val jpackageExecutable = packagingJavaLauncher.map { launcher ->
    launcher.metadata.installationPath
        .file(if (isWindows) "bin/jpackage.exe" else "bin/jpackage")
        .asFile.absolutePath
}

// JavaFX ships its native dylibs INSIDE the jars, and korTTY ships them exactly as Gluon signed
// them — never re-signed. Re-signing is not an escape hatch: `codesign --options runtime` on
// libjfxwebkit.dylib kills JavaScriptCore's JIT, and the app is SIGKILLed the instant JS runs, with
// NO crash report (commit 269ac8ea).
//
// The trap a bump has to clear is that Gluon's release signing is inconsistent per patch. 21.0.12
// was checked in full (13/13 dylibs on both mac classifiers): every one carries "Developer ID
// Application: Gluon Software BVBA" with a secure timestamp, which notarizes as-is. Spot-checking
// one dylib per patch on mac-aarch64 shows 21.0.0, 21.0.1 and 21.0.3-21.0.10 in the same shape,
// while 21.0.2 and 21.0.11 ship adhoc/linker-signed dylibs (flags=0x20002, no authority, no
// timestamp) that Apple's notary rejects. That is a per-release lottery, not a cutoff: 21.0.2 was
// simply the first patch tried, which is where the old "everything past the GA is broken" reading
// came from. So the rule for a bump is to pick a patch whose dylibs are Developer-ID signed —
// `./gradlew verifyJavaFxUpstreamSignatures` decides it in seconds against the resolved artifacts,
// runs as part of `test` on macOS, and verifyJpackageStaging re-checks the staged jars at packaging.
val javaFxVersion = "21.0.12"
val javaFxJsObjectVersion = "25.0.2"
val atlantaFxVersion = "3.0.0"
val sithtermfxVersion = "1.2.9"
val javaFxPlatform = when {
    isWindows -> "win"
    isMac && System.getProperty("os.arch", "").lowercase() in setOf("aarch64", "arm64") -> "mac-aarch64"
    isMac -> "mac"
    isLinux && System.getProperty("os.arch", "").lowercase() in setOf("aarch64", "arm64") -> "linux-aarch64"
    isLinux -> "linux"
    else -> throw GradleException("Unsupported JavaFX platform: ${System.getProperty("os.name")} ${System.getProperty("os.arch")}")
}
val javaFxJsObject = configurations.create("javaFxJsObject")

javafx {
    version = javaFxVersion
    modules = listOf("javafx.controls", "javafx.graphics", "javafx.media", "javafx.swing", "javafx.web")
}

val motherTerminalEffectPluginJarName = "kortty-terminal-effect-mother.jar"
val motherPluginSourceSet = sourceSets.create("motherPlugin") {
    java.setSrcDirs(listOf("src/motherPlugin/java"))
    resources.setSrcDirs(listOf("src/motherPlugin/resources"))
    compileClasspath += sourceSets.main.get().output.classesDirs + configurations.compileClasspath.get()
    runtimeClasspath += output + compileClasspath
}

tasks.named<JavaCompile>(motherPluginSourceSet.compileJavaTaskName) {
    dependsOn(tasks.named("compileJava"))
}

sourceSets.named("test") {
    compileClasspath += motherPluginSourceSet.output.classesDirs
    runtimeClasspath += motherPluginSourceSet.output.classesDirs
}

val motherTerminalEffectPluginJar = tasks.register<Jar>("motherTerminalEffectPluginJar") {
    group = "build"
    description = "Builds the exportable MOTHER terminal effect plugin JAR."
    dependsOn(tasks.named(motherPluginSourceSet.classesTaskName))
    archiveFileName.set(motherTerminalEffectPluginJarName)
    destinationDirectory.set(layout.buildDirectory.dir("terminal-effect-plugins"))
    from(motherPluginSourceSet.output)
}

val effectPackPluginJarName = "kortty-terminal-effect-pack.jar"
val effectPackPluginSourceSet = sourceSets.create("effectPackPlugin") {
    java.setSrcDirs(listOf("src/effectPackPlugin/java"))
    resources.setSrcDirs(listOf("src/effectPackPlugin/resources"))
    compileClasspath += sourceSets.main.get().output.classesDirs + configurations.compileClasspath.get()
    runtimeClasspath += output + compileClasspath
}

tasks.named<JavaCompile>(effectPackPluginSourceSet.compileJavaTaskName) {
    dependsOn(tasks.named("compileJava"))
}

sourceSets.named("test") {
    // classesDirs only: adding the pack resources would double-register the plugins
    // via ServiceLoader on the application classloader in tests.
    compileClasspath += effectPackPluginSourceSet.output.classesDirs
    runtimeClasspath += effectPackPluginSourceSet.output.classesDirs
}

val effectPackPluginJar = tasks.register<Jar>("effectPackPluginJar") {
    group = "build"
    description = "Builds the exportable terminal effect pack plugin JAR (10 built-in effects)."
    dependsOn(tasks.named(effectPackPluginSourceSet.classesTaskName))
    archiveFileName.set(effectPackPluginJarName)
    destinationDirectory.set(layout.buildDirectory.dir("terminal-effect-plugins"))
    from(effectPackPluginSourceSet.output)
}

tasks.named<ProcessResources>("processResources") {
    dependsOn(generateLlamaRuntimeReleaseConfig)
    dependsOn(generateAiCatalogReleaseConfig)
    dependsOn(motherTerminalEffectPluginJar)
    from(motherTerminalEffectPluginJar.flatMap { it.archiveFile }) {
        into("bundled-plugins/terminal-effects")
    }
    dependsOn(effectPackPluginJar)
    from(effectPackPluginJar.flatMap { it.archiveFile }) {
        into("bundled-plugins/terminal-effects")
    }
}

dependencies {
    constraints {
        implementation("com.google.guava:guava:33.8.0-jre") {
            because("google-java-format and Truth bring in Guava affected by GHSA-xxph-c9ww-hj94")
        }
    }

    // AtlantaFX supplies Java/CSS only. Its published POM targets OpenJFX 23, so exclude every
    // transitive OpenJFX module and keep korTTY's independently verified JavaFX 21.0.12 runtime.
    implementation("io.github.mkpaz:atlantafx-base:$atlantaFxVersion") {
        exclude(group = "org.openjfx")
    }

    // SSH
    implementation("org.apache.sshd:sshd-core:2.21.0")
    implementation("org.apache.sshd:sshd-common:2.21.0")
    implementation("org.apache.sshd:sshd-sftp:2.21.0")
    implementation("org.apache.sshd:sshd-mina:2.21.0")
    implementation("org.bouncycastle:bcprov-jdk18on:1.87")
    // 1.86 is the first release since 1.85 that ships both artifacts, so the version skew the
    // 1.85.2 bcprov-only patch forced is gone; keep them on the same version from here.
    implementation("org.bouncycastle:bcpkix-jdk18on:1.87")

    // ED25519 (EdDSA) key support for SSH is supplied by BouncyCastle above, via MINA SSHD's
    // BouncyCastleEdDSASupport backend. Do NOT add net.i2p.crypto:eddsa back: MINA prefers the
    // registrar literally named "EdDSA" (that library's) over every other provider, so its mere
    // presence on the classpath silently takes over Ed25519 again — and it is abandoned upstream
    // with an unfixed signature-malleability flaw (CVE-2020-36843, no patched release exists).

    // SithTermFX - Terminal emulator for JavaFX (built from source by installSithtermfxLocal)
    implementation("com.sithtermfx:sithtermfx-core:$sithtermfxVersion")
    implementation("com.sithtermfx:sithtermfx-ui:$sithtermfxVersion") {
        // Use korTTY's verified JavaFX runtime instead of SithTermFX's transitive OpenJFX modules.
        exclude(group = "org.openjfx")
    }
    
    // Lanterna - Text-based terminal emulator with better zoom support
    implementation("com.googlecode.lanterna:lanterna:3.1.5")
    
    // XML Binding (JAXB)
    implementation("jakarta.xml.bind:jakarta.xml.bind-api:4.0.6")
    runtimeOnly("org.glassfish.jaxb:jaxb-runtime:4.0.10")
    
    // ZIP encryption
    implementation("net.lingala.zip4j:zip4j:2.12.0")
    
    // Archive support (TAR.BZ2, 7z)
    implementation("org.apache.commons:commons-compress:1.28.0")
    implementation("commons-net:commons-net:3.13.0")
    implementation("org.tukaani:xz:1.13")
    
    // jfiglet - ASCII art banners (FIGfonts)
    implementation("com.github.lalyos:jfiglet:0.0.9")
    
    // Password strength (zxcvbn – offline, no network)
    implementation("com.nulab-inc:zxcvbn:1.9.0")
    
    // TOML parsing for the enterprise admin policy file (kortty-policy.toml)
    implementation("org.tomlj:tomlj:2.2.0")

    // JSON parsing for translation API responses
    implementation("com.google.code.gson:gson:2.15.0")
    implementation("org.commonmark:commonmark:0.33.0")
    implementation("org.commonmark:commonmark-ext-gfm-strikethrough:0.33.0")
    implementation("com.knuddels:jtokkit:1.1.0")
    implementation("org.apache.pdfbox:pdfbox:3.0.8")
    implementation("com.google.googlejavaformat:google-java-format:2.0.0")

    // The JDK's built-in jdk.jsobject module is deprecated for removal on JDK 25,
    // so on JDK 25+ we supply it externally via the JavaFX artifact. On JDK 21
    // the module is still built in AND that javac
    // cannot read the 25.x module-info (Java 23 bytecode, class version 67.0) —
    // so we must NOT put the external artifact on the compile path there.
    if (korttyJavaVersion >= 24) {
        val javaFxJsObjectDependency = "org.openjfx:jdk-jsobject:$javaFxJsObjectVersion:$javaFxPlatform"
        compileOnly(javaFxJsObjectDependency)
        javaFxJsObject(javaFxJsObjectDependency)
    }

    // PTY support for native Mosh client.
    // PINNED to 0.12.25 — the last release that ships ONLY libpty.dylib. Every
    // release from 0.12.26 onward (verified: 0.12.35) AND all 0.13.x additionally
    // bundle resources/com/pty4j/native/darwin/pty4j-unix-spawn-helper, an
    // UNSIGNED native macOS binary. jpackage embeds the jar verbatim and that
    // helper is never code-signed, so Apple notarization fails with "Archive
    // contains critical validation errors" in build-release.yml. 0.12.25 notarizes
    // cleanly. Do NOT bump until pty4j ships a notarization-friendly helper, or
    // until the macOS signing step is taught to sign jar-internal natives.
    implementation("org.jetbrains.pty4j:pty4j:0.12.25")

    // zstd for session-journal rotated-part compression (better ratio than gzip on repetitive
    // terminal output, long-window mode spans a whole part). Ships one native libzstd-jni per
    // OS/arch inside the jar; prepareSlimRuntimeJars strips foreign platforms and the retained
    // macOS dylib is re-signed by signMacBundledNativeLibraries — an unsigned bundled .dylib
    // fails Apple notarization (same story as the pty4j pin above).
    implementation("com.github.luben:zstd-jni:1.6.0-3")

    // Serial-port connections (ConnectionProtocol.SERIAL). Ships one native per OS/arch inside the
    // jar (Windows/Linux/OSX plus BSD, Solaris and Android); prepareSlimRuntimeJars keeps only the
    // target's, and the retained macOS .jnilib is re-signed by signMacBundledNativeLibraries. The
    // library extracts it to ~/.jSerialComm at runtime — the embedded signature travels with it.
    implementation("com.fazecast:jSerialComm:2.11.4")

    // Native desktop power-management integration. pty4j already brings these transitively, but
    // korTTY uses their APIs directly, so keep the compile/runtime contract explicit and pinned.
    implementation("net.java.dev.jna:jna:5.19.1")
    implementation("net.java.dev.jna:jna-platform:5.19.1")

    // Logging
    implementation("org.slf4j:slf4j-api:2.0.20")
    implementation("ch.qos.logback:logback-classic:1.6.10")
    
    // Testing
    testImplementation("com.google.truth:truth:1.4.5")
    testImplementation("org.testng:testng:7.13.0")
}

val googleJavaFormatJvmArgs = listOf(
    "--add-exports=jdk.compiler/com.sun.tools.javac.api=ALL-UNNAMED",
    "--add-exports=jdk.compiler/com.sun.tools.javac.code=ALL-UNNAMED",
    "--add-exports=jdk.compiler/com.sun.tools.javac.file=ALL-UNNAMED",
    "--add-exports=jdk.compiler/com.sun.tools.javac.parser=ALL-UNNAMED",
    "--add-exports=jdk.compiler/com.sun.tools.javac.tree=ALL-UNNAMED",
    "--add-exports=jdk.compiler/com.sun.tools.javac.util=ALL-UNNAMED"
)

application {
    // Keep the process entry point free of JavaFX types. Windows ARM needs to select the
    // software Prism pipeline before Application is loaded when this x64 build runs emulated.
    mainClass.set("de.kortty.Launcher")
    applicationDefaultJvmArgs = googleJavaFormatJvmArgs
}

// Every portable Java distribution carries the same canonical license as the source tree.
// Keep dependency licenses in their own artifacts; this file identifies korTTY itself.
distributions {
    main {
        contents {
            from(layout.projectDirectory.file("LICENSE"))
        }
    }
}

// A plain Java launcher has no macOS bundle identity. Give development notifications their own
// app bundle so clicks can return to this JVM rather than opening Script Editor.
if (isMac) {
    val notificationApp = layout.buildDirectory.dir("dev-notifier/korTTY Notifications.app")
    val helperExecutable = notificationApp.map { it.file("Contents/MacOS/kortty-notifications") }
    val buildDevNotificationHelper = tasks.register<Exec>("buildDevNotificationHelper") {
        group = "application"
        description = "Builds the native macOS notification helper for gradlew run (requires Xcode Command Line Tools)."
        inputs.files("package/macos/notifications/main.swift", "package/macos/notifications/Info.plist",
            "src/main/resources/icon/kortty_icon.icns")
        outputs.dir(notificationApp)
        doFirst {
            val contents = notificationApp.get().dir("Contents").asFile
            File(contents, "MacOS").mkdirs()
            file("package/macos/notifications/Info.plist").copyTo(File(contents, "Info.plist"), overwrite = true)
            File(contents, "Resources").mkdirs()
            file("src/main/resources/icon/kortty_icon.icns")
                .copyTo(File(contents, "Resources/kortty_icon.icns"), overwrite = true)
        }
        commandLine("/usr/bin/xcrun", "swiftc", "-swift-version", "6", "-O",
            "package/macos/notifications/main.swift", "-o", helperExecutable.get().asFile.absolutePath)
        doLast {
            providers.exec {
                commandLine("/usr/bin/codesign", "--force", "--sign", "-",
                    "--identifier", "de.kortty.dev.notifications", notificationApp.get().asFile.absolutePath)
            }.result.get().assertNormalExitValue()
        }
    }
    tasks.named<JavaExec>("run") {
        dependsOn(buildDevNotificationHelper)
        systemProperty("kortty.devNotificationHelper", helperExecutable.get().asFile.absolutePath)
    }
    tasks.register<JavaExec>("macNotificationClickSmoke") {
        group = "verification"
        description = "Manual macOS test: click the notification to restore and focus its window and tab."
        dependsOn(tasks.testClasses, buildDevNotificationHelper)
        classpath = sourceSets["test"].runtimeClasspath
        mainClass.set("de.kortty.ui.MacNotificationClickSmoke")
        jvmArgs("--enable-native-access=ALL-UNNAMED")
        systemProperty("kortty.devNotificationHelper", helperExecutable.get().asFile.absolutePath)
    }
}

tasks.named<JavaExec>("run") {
    dependsOn("copyBundledFormatters")
    systemProperty("kortty.formatters.dir", layout.buildDirectory.dir("bundled-formatters").get().asFile.absolutePath)
    // Dev-only enterprise-policy testing: ./gradlew run -Pkortty.policyFile=/path/policy.toml
    // (the override is ignored in packaged builds — see PolicyLocator).
    (findProperty("kortty.policyFile") as String?)?.let {
        systemProperty("kortty.policy.file", it)
    }
}

// ==================== SithTermFX from source (no GitHub token required) ====================

val sithtermfxDir = layout.projectDirectory.dir("vendor/sithtermfx")

tasks.register("cloneSithtermfx") {
    // The local install task already skips precisely these pinned Maven artifacts.
    onlyIf { !installedSithtermfxIsPresent() }
    group = "build"
    description = "Clone SithTermFX source at v$sithtermfxVersion into vendor/sithtermfx (no token required)."
    val dir = sithtermfxDir.asFile
    doLast {
        val needClone = when {
            !dir.isDirectory -> true
            !dir.resolve("pom.xml").isFile -> true
            else -> {
                val check = ProcessBuilder("git", "describe", "--tags", "--exact-match")
                    .directory(dir)
                    .redirectError(ProcessBuilder.Redirect.PIPE)
                    .redirectOutput(ProcessBuilder.Redirect.PIPE)
                    .start()
                check.waitFor()
                check.inputStream.bufferedReader().readText().trim() != "v$sithtermfxVersion"
            }
        }
        if (needClone) {
            dir.parentFile.mkdirs()
            if (dir.exists()) project.delete(dir)
            val proc = ProcessBuilder(
                "git", "clone", "--depth", "1", "--branch", "v$sithtermfxVersion",
                "https://github.com/chardonnay/SithTermFX.git", dir.absolutePath
            ).directory(project.rootDir).inheritIO().start()
            if (proc.waitFor() != 0) throw GradleException("git clone SithTermFX failed")
        }
    }
}

fun mavenLocalSithtermfxJar(artifactId: String) = File(System.getProperty("user.home"), ".m2/repository/com/sithtermfx/$artifactId/$sithtermfxVersion/$artifactId-$sithtermfxVersion.jar")
val mavenLocalSithtermfxCore = mavenLocalSithtermfxJar("sithtermfx-core")
val mavenLocalSithtermfxUi = mavenLocalSithtermfxJar("sithtermfx-ui")

// SithTermFX 1.2.3+ ships every fix korTTY used to patch in (CSI push-back bounds, bottom-row
// hyperlink boundary, Cmd-shortcut KEY_TYPED), so the tag is built as released. The pinning tests
// ControlSequenceBoundsPatchTest, TerminalPanelBoundaryPatchTest and
// TerminalPanelShortcutKeyTypedPatchTest guard that behaviour against a regressing upgrade.
fun installedSithtermfxIsPresent(): Boolean =
    mavenLocalSithtermfxCore.isFile && mavenLocalSithtermfxUi.isFile

tasks.register<Exec>("installSithtermfxLocal") {
    group = "build"
    description = "Build SithTermFX from source and install to local Maven repo (requires Maven)."
    dependsOn("cloneSithtermfx")
    workingDir(sithtermfxDir)
    // Use SITHTERMFX_JDK_HOME or -Psithtermfx.jdkHome for Maven (CI may build SithTermFX in workflow instead)
    val jdkHome = project.findProperty("sithtermfx.jdkHome")?.toString()?.takeIf { it.isNotBlank() }
        ?: System.getenv("SITHTERMFX_JDK_HOME")
        ?: System.getenv("JAVA_HOME")
    if (jdkHome != null) {
        environment("JAVA_HOME", jdkHome)
    }
    // SithTermFX's inherited compiler-plugin is too old for clean JDK 21/25
    // workers. Add the same pinned release-17 plugin used by release CI before
    // invoking Maven; the source/target flags remain a compatibility fallback.
    doFirst {
        val pom = sithtermfxDir.asFile.resolve("pom.xml")
        if (pom.isFile) {
            val text = pom.readText()
            if (!text.contains("<artifactId>maven-compiler-plugin</artifactId>")) {
                val buildBlock = """    <build>
                  <plugins>
                      <plugin>
                          <groupId>org.apache.maven.plugins</groupId>
                          <artifactId>maven-compiler-plugin</artifactId>
                          <version>3.13.0</version>
                          <configuration>
                              <release>17</release>
                          </configuration>
                      </plugin>
                  </plugins>
              </build>

"""
                pom.writeText(text.replaceFirst("    <profiles>\\n".toRegex(), buildBlock + "    <profiles>\n"))
            }
        }
    }
    val mavenArguments = listOf(
        "-q",
        "-DskipTests",
        "-Dmaven.compiler.source=17",
        "-Dmaven.compiler.target=17",
        "install"
    )
    if (isWindows) {
        commandLine(listOf("cmd", "/c", "mvn.cmd") + mavenArguments)
    } else {
        commandLine(listOf("mvn") + mavenArguments)
    }
    onlyIf {
        sithtermfxDir.asFile.resolve("pom.xml").isFile && !installedSithtermfxIsPresent()
    }
}

val javaFxAlignmentConfigurationNames = listOf(
    "compileClasspath",
    "runtimeClasspath",
    "testCompileClasspath",
    "testRuntimeClasspath",
    "javaFxJsObject"
)
val javaFxRuntimeConfigurationNames = setOf("runtimeClasspath", "testRuntimeClasspath")

val verifyJavaFxDependencyAlignment = tasks.register("verifyJavaFxDependencyAlignment") {
    group = "verification"
    description = "Fails when resolved OpenJFX modules drift from korTTY's pinned JavaFX versions."
    // The classpaths contain locally built SithTermFX artifacts, so make the standalone gate usable
    // on a clean checkout as well as through compileJava.
    dependsOn("installSithtermfxLocal")
    inputs.property("javaFxVersion", javaFxVersion)
    inputs.property("javaFxJsObjectVersion", javaFxJsObjectVersion)

    doLast {
        val violations = mutableListOf<String>()

        javaFxAlignmentConfigurationNames.forEach { configurationName ->
            val openJfxModules = configurations.getByName(configurationName)
                .incoming.resolutionResult.allComponents
                .mapNotNull { component -> component.id as? ModuleComponentIdentifier }
                .filter { component -> component.group == "org.openjfx" }
                .distinctBy { component ->
                    "${component.group}:${component.module}:${component.version}"
                }

            openJfxModules.forEach { component ->
                val expectedVersion = if (component.module == "jdk-jsobject") {
                    javaFxJsObjectVersion
                } else {
                    javaFxVersion
                }
                if (component.version != expectedVersion) {
                    violations += "$configurationName: ${component.group}:${component.module}:${component.version} " +
                        "(expected $expectedVersion)"
                }
                if (configurationName in javaFxRuntimeConfigurationNames &&
                    component.module == "jdk-jsobject"
                ) {
                    violations += "$configurationName must not package org.openjfx:jdk-jsobject"
                }
            }

            if (configurationName in setOf("compileClasspath", "runtimeClasspath") &&
                openJfxModules.none { component -> component.module.startsWith("javafx-") }
            ) {
                violations += "$configurationName resolved no standard JavaFX modules"
            }
        }

        if (violations.isNotEmpty()) {
            throw GradleException(
                "Mixed JavaFX dependency versions:\n" + violations.joinToString("\n")
            )
        }
    }
}

tasks.named("compileJava") {
    dependsOn("installSithtermfxLocal", verifyJavaFxDependencyAlignment)
}

tasks.withType<JavaCompile>().configureEach {
    // Only upgrade the module path when the external jdk.jsobject artifact is
    // present (JDK 25+); on JDK 21 the config is empty and the JDK module is used.
    if (!javaFxJsObject.isEmpty) {
        options.compilerArgs.addAll(listOf("--upgrade-module-path", javaFxJsObject.asPath))
    }
    // NOTE: MacGlassQuitHook uses the internal com.sun.glass.ui.Application. No --add-exports is
    // needed at COMPILE time because the JavaFX artifacts are on the compile CLASS PATH here (the
    // unnamed module can read every package). The dev-run task and jpackage DO add the export,
    // because they put JavaFX on the module path where com.sun.glass.ui is only a qualified export.
}

// ==================== jpackage Konfiguration ====================

val jpackageDir = layout.buildDirectory.dir("jpackage")
val jpackageInput = layout.buildDirectory.dir("jpackage-input")

// The second jpackage launcher: the kortty-cli control client. Its properties file lives OUTSIDE
// build/jpackage-input on purpose — everything under --input is copied verbatim into the image's
// app/ directory, so a properties file there would ship inside the application.
val jpackageLauncherDir = layout.buildDirectory.dir("jpackage-launchers")
val cliLauncherProperties = jpackageLauncherDir.map { it.file("kortty-cli.properties") }
// The session worker (de.kortty.core.worker.SessionWorkerMain): one isolated SSH session per process.
val workerLauncherProperties = jpackageLauncherDir.map { it.file("kortty-session-worker.properties") }

val prepareCliLauncherProperties = tasks.register("prepareCliLauncherProperties") {
    group = "build"
    description = "Writes the jpackage --add-launcher properties for the kortty-cli control launcher and the session worker."
    outputs.file(cliLauncherProperties)
    outputs.file(workerLauncherProperties)
    doLast {
        val target = cliLauncherProperties.get().asFile
        target.parentFile.mkdirs()
        // java-options REPLACES the command line's --java-options wholesale rather than appending,
        // so this list must stand on its own: inheriting the GUI's
        // --add-exports=javafx.graphics/... would print "Unknown module" on stderr at every CLI
        // start, which is harmless for a GUI and poison for a tool whose stderr scripts parse.
        // Values are whitespace-split into separate options, so no single option may contain a space.
        // main-jar is deliberately omitted so the CLI inherits the GUI's classpath.
        val lines = mutableListOf(
            "main-class=de.kortty.cli.KorttyCli",
            "description=korTTY control CLI",
            "java-options=-XX:+UseSerialGC -XX:TieredStopAtLevel=1 -Xms16m -Xmx256m"
        )
        // Keys absent from the file are INHERITED from the main launcher, so a console tool would
        // otherwise gain a desktop entry, a Start-menu entry and a desktop shortcut.
        if (isLinux) {
            lines.add("linux-shortcut=false")
        }
        if (isWindows) {
            // A GUI-subsystem launcher cannot write to the console it was started from.
            lines.add("win-console=true")
            lines.add("win-menu=false")
            lines.add("win-shortcut=false")
        }
        target.writeText(lines.joinToString("\n") + "\n")

        // The session worker: a small heap, no perf-data file (its sandbox forbids writing it), logging
        // to stderr only (its stdout is the control channel). Never a menu entry or shortcut.
        val worker = workerLauncherProperties.get().asFile
        val workerLines = mutableListOf(
            "main-class=de.kortty.core.worker.SessionWorkerMain",
            "description=korTTY session worker",
            "java-options=-XX:+UseSerialGC -XX:TieredStopAtLevel=1 -Xms16m -Xmx128m -XX:-UsePerfData " +
                "-Djava.awt.headless=true -Dlogback.configurationFile=logback-worker.xml"
        )
        if (isLinux) {
            workerLines.add("linux-shortcut=false")
        }
        if (isWindows) {
            // GUI subsystem: started by korTTY through pipes, it must never open a console window.
            workerLines.add("win-console=false")
            workerLines.add("win-menu=false")
            workerLines.add("win-shortcut=false")
        }
        worker.writeText(workerLines.joinToString("\n") + "\n")
    }
}

// ==================== Gebuendelte Code-Formatter ====================

val formatterDownloadDir = layout.buildDirectory.dir("formatter-downloads")
val bundledFormatterDir = layout.buildDirectory.dir("bundled-formatters")
val bundledMosh4jDir = layout.buildDirectory.dir("bundled-mosh4j")
val slimRuntimeJarDir = layout.buildDirectory.dir("slim-runtime-jars")
val monacoBuildNodeDir = layout.buildDirectory.dir("monaco-node")
val formatterNodeVersion = "24.24.0"
val formatterShfmtVersion = "3.13.1"
val formatterPrettierVersion = "3.6.2"
val formatterPrettierSha256 = "bc81ab83674f175a8601b7d013786f48ec2507dd4a5fcf3415831ff13a875bdf"
val formatterSqlFormatterVersion = "15.7.3"
val formatterSqlFormatterSha256 = "5ec54da8958d4ad9f6c948a8032ce55a2444361a9a9223766f8b4e75d2b29819"
val formatterPerlTidyVersion = "20260204"
val monacoEditorVersion = "0.58.0"
val monacoEditorSha256 = "253af1cef64c21ada6743ab7b6786116fa00e30a0a42107f860e7a745d0ebfde"
val monacoEsbuildVersion = "0.28.2"
val monacoEsbuildSha256 = "e045f94c235c7adc50e77ba2a579c7bec41b496b6b47c3a7845f7c1e19959a88"
val monacoDomPurifyVersion = "3.5.1"
val monacoDomPurifySha256 = "a13c474a366d6541480de303d81602ee7c5c2f1f4f343e8ccb0cc004a4e9e7ca"

fun formatterArch(): String = when (System.getProperty("os.arch", "").lowercase()) {
    "aarch64", "arm64" -> "arm64"
    "x86_64", "amd64" -> "x64"
    else -> System.getProperty("os.arch", "").lowercase()
}

fun shfmtAsset(): Pair<String, String>? {
    val arch = formatterArch()
    return when {
        isMac && arch == "x64" -> "shfmt_v${formatterShfmtVersion}_darwin_amd64" to "6feedafc72915794163114f512348e2437d080d0047ef8b8fa2ec63b575f12af"
        isMac && arch == "arm64" -> "shfmt_v${formatterShfmtVersion}_darwin_arm64" to "9680526be4a66ea1ffe988ed08af58e1400fe1e4f4aef5bd88b20bb9b3da33f8"
        isLinux && arch == "x64" -> "shfmt_v${formatterShfmtVersion}_linux_amd64" to "fb096c5d1ac6beabbdbaa2874d025badb03ee07929f0c9ff67563ce8c75398b1"
        isLinux && arch == "arm64" -> "shfmt_v${formatterShfmtVersion}_linux_arm64" to "32d92acaa5cd8abb29fc49dac123dc412442d5713967819d8af2c29f1b3857c7"
        isWindows && arch == "x64" -> "shfmt_v${formatterShfmtVersion}_windows_amd64.exe" to "60cd368533d0ad73fa86d93d5bbf95ef40587245ce684ed138c1b31557b5fe97"
        else -> null
    }
}

fun nodeArchive(): Pair<String, String>? {
    val arch = formatterArch()
    return when {
        isMac && arch == "x64" -> "node-v${formatterNodeVersion}-darwin-x64.tar.gz" to "584e8ea7a28ae61bd74d550c23883026b6febf7c0def35588a0ff62128875272"
        isMac && arch == "arm64" -> "node-v${formatterNodeVersion}-darwin-arm64.tar.gz" to "a729e07b7a04780eaf657544ab0a6d6c25a64a06f835cbc4caf50d9fe4126e14"
        isLinux && arch == "x64" -> "node-v${formatterNodeVersion}-linux-x64.tar.gz" to "dde10a3a9dc4b3a942ecd0aef322dd9ed3ad869eebe7988cfba8101efd6ea937"
        isLinux && arch == "arm64" -> "node-v${formatterNodeVersion}-linux-arm64.tar.gz" to "b6f6681e3560e4d61ffbcd6686e25640624276f4b6b28015647bbeee0fb9a5a8"
        isWindows && arch == "x64" -> "node-v${formatterNodeVersion}-win-x64.zip" to "97cde0e6f2bfc44422cdb37ea507ca06f257b8bd70852ee532d44684e46561fc"
        else -> null
    }
}

fun sha256(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            digest.update(buffer, 0, read)
        }
    }
    return digest.digest().joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }
}

fun downloadPinned(url: String, target: File, expectedSha256: String) {
    target.parentFile.mkdirs()
    if (!target.isFile || sha256(target) != expectedSha256) {
        URI(url).toURL().openStream().use { input ->
            target.outputStream().use { output -> input.copyTo(output) }
        }
    }
    val actual = sha256(target)
    if (!actual.equals(expectedSha256, ignoreCase = true)) {
        throw GradleException("Checksum mismatch for ${target.name}: expected $expectedSha256, got $actual")
    }
}

fun download(url: String, target: File) {
    target.parentFile.mkdirs()
    if (!target.isFile) {
        URI(url).toURL().openStream().use { input ->
            target.outputStream().use { output -> input.copyTo(output) }
        }
    }
}

fun littleEndian16(bytes: ByteArray, offset: Int): Int =
    (bytes[offset].toInt() and 0xff) or ((bytes[offset + 1].toInt() and 0xff) shl 8)

fun littleEndian32(bytes: ByteArray, offset: Int): Int =
    littleEndian16(bytes, offset) or (littleEndian16(bytes, offset + 2) shl 16)

fun validateNativeArchitecture(nativeFile: File, targetArch: String) {
    val bytes = nativeFile.readBytes()
    val valid = when {
        isMac -> {
            bytes.size >= 8 && littleEndian32(bytes, 0) == 0xfeedfacf.toInt() &&
                littleEndian32(bytes, 4) == if (targetArch == "arm64") 0x0100000c else 0x01000007
        }
        isLinux -> {
            val expectedMachine = if (targetArch == "arm64") 183 else 62
            bytes.size >= 20 && bytes[0] == 0x7f.toByte() && bytes[1] == 'E'.code.toByte() &&
                bytes[2] == 'L'.code.toByte() && bytes[3] == 'F'.code.toByte() && bytes[5] == 1.toByte() &&
                littleEndian16(bytes, 18) == expectedMachine
        }
        isWindows -> {
            if (bytes.size < 64 || bytes[0] != 'M'.code.toByte() || bytes[1] != 'Z'.code.toByte()) {
                false
            } else {
                val peOffset = littleEndian32(bytes, 0x3c)
                val expectedMachine = if (targetArch == "arm64") 0xaa64 else 0x8664
                peOffset >= 0 && peOffset + 6 <= bytes.size &&
                    bytes[peOffset] == 'P'.code.toByte() && bytes[peOffset + 1] == 'E'.code.toByte() &&
                    littleEndian16(bytes, peOffset + 4) == expectedMachine
            }
        }
        else -> false
    }
    if (!valid) {
        throw GradleException("Native binary has the wrong architecture for $osName/$targetArch: ${nativeFile.name}")
    }
}

fun stripFirstPathSegment(details: org.gradle.api.file.FileCopyDetails) {
    val segments = details.relativePath.segments
    if (segments.size > 1) {
        details.relativePath = org.gradle.api.file.RelativePath(true, *segments.drop(1).toTypedArray())
    }
}

val cleanBundledFormatterDir = tasks.register<Delete>("cleanBundledFormatterDir") {
    delete(bundledFormatterDir)
}

tasks.register("copyBundledShfmt") {
    group = "build"
    description = "Downloads pinned shfmt and copies it into the jpackage formatter directory."
    doLast {
        val asset = shfmtAsset()
        if (asset == null) {
            logger.warn("No bundled shfmt asset configured for ${System.getProperty("os.name")} ${System.getProperty("os.arch")}; skipping.")
            return@doLast
        }
        val (assetName, checksum) = asset
        val downloadFile = formatterDownloadDir.get().asFile.resolve(assetName)
        downloadPinned(
            "https://github.com/mvdan/sh/releases/download/v$formatterShfmtVersion/$assetName",
            downloadFile,
            checksum
        )
        val executableName = if (isWindows) "shfmt.exe" else "shfmt"
        val target = bundledFormatterDir.get().asFile.resolve("bin").resolve(executableName)
        target.parentFile.mkdirs()
        downloadFile.copyTo(target, overwrite = true)
        target.setExecutable(true, false)
    }
}

fun monacoNodeExecutable(): File {
    val nodeRoot = monacoBuildNodeDir.get().asFile
    return if (isWindows) nodeRoot.resolve("node.exe") else nodeRoot.resolve("bin/node")
}

fun monacoNpmCliScript(): File {
    // The Windows Node .zip ships npm at <root>/node_modules/npm, while the Unix
    // tarballs ship it at <root>/lib/node_modules/npm. Resolve per-OS, otherwise
    // node.exe is handed a non-existent script path on Windows and npm never runs.
    val root = monacoBuildNodeDir.get().asFile
    return if (isWindows) {
        root.resolve("node_modules/npm/bin/npm-cli.js")
    } else {
        root.resolve("lib/node_modules/npm/bin/npm-cli.js")
    }
}

fun runBundledNodeCommand(workingDirectory: File, vararg command: String) {
    val nodeBinDir = File(command.first()).parentFile.absolutePath
    val builder = ProcessBuilder(command.toList())
        .directory(workingDirectory)
        .redirectErrorStream(true) // merge stderr into stdout so npm errors are visible
    val environment = builder.environment()
    val pathVar = environment["PATH"]
    environment["PATH"] = if (pathVar.isNullOrBlank()) {
        nodeBinDir
    } else {
        "$nodeBinDir${File.pathSeparator}$pathVar"
    }
    // Capture+echo the output. Relying on inheritIO() produced NO visible output
    // for failures in CI, which made Windows npm failures undiagnosable.
    val process = builder.start()
    val output = process.inputStream.bufferedReader().use { it.readText() }
    val exitCode = process.waitFor()
    if (output.isNotBlank()) {
        println(output)
    }
    if (exitCode != 0) {
        throw GradleException(
            "Command failed with exit code $exitCode: ${command.joinToString(" ")}\n$output"
        )
    }
}

val monacoWorkspaceDir = layout.buildDirectory.dir("monaco-workspace")
val monacoGeneratedResourceDir = layout.buildDirectory.dir("generated-monaco-resources")
val mermaidGeneratedResourceDir = layout.buildDirectory.dir("generated-mermaid-resources")
val mathJaxGeneratedResourceDir = layout.buildDirectory.dir("generated-mathjax-resources")
val formatterWebGeneratedResourceDir = layout.buildDirectory.dir("generated-formatter-web-resources")

tasks.register("copyMonacoBuildNode") {
    group = "build"
    description = "Downloads pinned Node.js LTS for the Monaco build workspace without touching jpackage inputs."
    val asset = nodeArchive()
    inputs.property("nodeArchiveName", asset?.first.orEmpty())
    inputs.property("nodeArchiveSha256", asset?.second.orEmpty())
    outputs.dir(monacoBuildNodeDir)
    doLast {
        val (archiveName, expectedSha256) = asset
            ?: throw GradleException("No bundled Node.js archive configured for ${System.getProperty("os.name")} ${System.getProperty("os.arch")}")
        val downloadBase = "https://nodejs.org/dist/v$formatterNodeVersion"
        val archive = formatterDownloadDir.get().asFile.resolve(archiveName)
        downloadPinned("$downloadBase/$archiveName", archive, expectedSha256)

        val unpackDir = layout.buildDirectory.get().asFile.resolve("monaco-node-unpack")
        delete(unpackDir)
        unpackDir.mkdirs()
        copy {
            from(if (archiveName.endsWith(".zip")) zipTree(archive) else tarTree(resources.gzip(archive)))
            into(unpackDir)
        }
        val unpackedRoot = unpackDir.listFiles()?.singleOrNull { it.isDirectory }
            ?: throw GradleException("Could not find unpacked Node.js root for $archiveName")
        val target = monacoBuildNodeDir.get().asFile
        delete(target)
        copy {
            from(unpackedRoot)
            into(target)
        }
        val nodeExecutable = monacoNodeExecutable()
        nodeExecutable.setExecutable(true, false)
    }
}

tasks.register("prepareMonacoWorkspace") {
    group = "build"
    description = "Creates a pinned Monaco/npm workspace under build/ without using a global Node.js installation."
    dependsOn("copyMonacoBuildNode")
    inputs.dir("src/monaco")
    inputs.property("monacoEditorVersion", monacoEditorVersion)
    inputs.property("monacoEditorSha256", monacoEditorSha256)
    inputs.property("monacoEsbuildVersion", monacoEsbuildVersion)
    inputs.property("monacoEsbuildSha256", monacoEsbuildSha256)
    inputs.property("monacoDomPurifyVersion", monacoDomPurifyVersion)
    inputs.property("monacoDomPurifySha256", monacoDomPurifySha256)
    outputs.dir(monacoWorkspaceDir)
    doLast {
        val workspace = monacoWorkspaceDir.get().asFile
        delete(workspace)
        workspace.mkdirs()
        copy {
            from("src/monaco")
            into(workspace.resolve("src"))
        }
        // npm resolves relative file: specs on every OS, including Windows.
        fun npmTarball(packageName: String, packageVersion: String, checksum: String): String {
            val name = "$packageName-$packageVersion.tgz"
            val cached = formatterDownloadDir.get().asFile.resolve(name)
            downloadPinned("https://registry.npmjs.org/$packageName/-/$name", cached, checksum)
            cached.copyTo(workspace.resolve(name), overwrite = true)
            return "file:$name"
        }
        val editor = npmTarball("monaco-editor", monacoEditorVersion, monacoEditorSha256)
        val esbuild = npmTarball("esbuild", monacoEsbuildVersion, monacoEsbuildSha256)
        val domPurify = npmTarball("dompurify", monacoDomPurifyVersion, monacoDomPurifySha256)
        workspace.resolve("package.json").writeText(
            """
            {
              "private": true,
              "type": "module",
              "scripts": {
                "build": "node src/build-monaco.mjs ${monacoGeneratedResourceDir.get().asFile.resolve("monaco").absolutePath.replace("\\", "\\\\")}"
              },
              "dependencies": {
                "esbuild": "$esbuild",
                "dompurify": "$domPurify",
                "monaco-editor": "$editor"
              },
              "overrides": {
                "dompurify": "$domPurify"
              }
            }
            """.trimIndent()
        )
        runBundledNodeCommand(
            workspace,
            monacoNodeExecutable().absolutePath,
            monacoNpmCliScript().absolutePath,
            "install",
            "--package-lock-only",
            "--ignore-scripts"
        )
        runBundledNodeCommand(
            workspace,
            monacoNodeExecutable().absolutePath,
            monacoNpmCliScript().absolutePath,
            "ci",
            "--ignore-scripts"
        )
        val monacoArchive = workspace.resolve("node_modules/monaco-editor/package.json")
        if (!monacoArchive.isFile) {
            throw GradleException("monaco-editor $monacoEditorVersion was not installed in the local build workspace")
        }
        if (!monacoArchive.readText().contains("\"version\": \"$monacoEditorVersion\"")) {
            throw GradleException("Installed monaco-editor package does not match $monacoEditorVersion")
        }
    }
}

tasks.register("bundleMonacoEditor") {
    group = "build"
    description = "Bundles Monaco Editor and its web workers as local JavaFX WebView resources."
    dependsOn("prepareMonacoWorkspace")
    inputs.dir("src/monaco")
    inputs.file(monacoWorkspaceDir.map { it.file("package-lock.json") })
    outputs.dir(monacoGeneratedResourceDir)
    doLast {
        val outputDir = monacoGeneratedResourceDir.get().asFile
        delete(outputDir)
        runBundledNodeCommand(
            monacoWorkspaceDir.get().asFile,
            monacoNodeExecutable().absolutePath,
            monacoNpmCliScript().absolutePath,
            "run",
            "build"
        )
    }
}

// ---- Node-free browser formatter assets -------------------------------------
// JavaFX WebView already ships a JavaScript engine for Monaco, the guide and chat rendering.
// Bundle only Prettier's browser API/plugins and sql-formatter's UMD build instead of a ~114 MiB
// Node runtime plus complete npm package trees.
tasks.register("prepareFormatterWebResources") {
    group = "build"
    description = "Extracts the pinned Node-free Prettier and SQL formatter browser bundles."
    inputs.property("prettierVersion", formatterPrettierVersion)
    inputs.property("prettierSha256", formatterPrettierSha256)
    inputs.property("sqlFormatterVersion", formatterSqlFormatterVersion)
    inputs.property("sqlFormatterSha256", formatterSqlFormatterSha256)
    outputs.dir(formatterWebGeneratedResourceDir)
    doLast {
        val outputRoot = formatterWebGeneratedResourceDir.get().asFile
        val outputDir = outputRoot.resolve("formatters-web")
        delete(outputRoot)
        outputDir.mkdirs()

        val prettierArchive = formatterDownloadDir.get().asFile.resolve("prettier-$formatterPrettierVersion.tgz")
        downloadPinned(
            "https://registry.npmjs.org/prettier/-/prettier-$formatterPrettierVersion.tgz",
            prettierArchive,
            formatterPrettierSha256
        )
        val prettierFiles = mapOf(
            "package/standalone.js" to "prettier-standalone.js",
            "package/plugins/babel.js" to "prettier-plugin-babel.js",
            "package/plugins/estree.js" to "prettier-plugin-estree.js",
            "package/plugins/typescript.js" to "prettier-plugin-typescript.js",
            "package/plugins/html.js" to "prettier-plugin-html.js",
            "package/plugins/postcss.js" to "prettier-plugin-postcss.js"
        )
        copy {
            from(tarTree(resources.gzip(prettierArchive)))
            include(prettierFiles.keys)
            eachFile {
                val targetName = prettierFiles[path]
                    ?: throw GradleException("Unexpected Prettier browser resource: $path")
                relativePath = org.gradle.api.file.RelativePath(true, targetName)
            }
            includeEmptyDirs = false
            into(outputDir)
        }

        val sqlArchive = formatterDownloadDir.get().asFile.resolve("sql-formatter-$formatterSqlFormatterVersion.tgz")
        downloadPinned(
            "https://registry.npmjs.org/sql-formatter/-/sql-formatter-$formatterSqlFormatterVersion.tgz",
            sqlArchive,
            formatterSqlFormatterSha256
        )
        copy {
            from(tarTree(resources.gzip(sqlArchive)))
            include("package/dist/sql-formatter.min.cjs")
            eachFile { relativePath = org.gradle.api.file.RelativePath(true, "sql-formatter.js") }
            includeEmptyDirs = false
            into(outputDir)
        }

        val expectedFiles = prettierFiles.values + "sql-formatter.js"
        val missing = expectedFiles.filterNot { outputDir.resolve(it).isFile }
        if (missing.isNotEmpty()) {
            throw GradleException("Missing browser formatter resources: ${missing.joinToString()}")
        }
    }
}

tasks.named<ProcessResources>("processResources") {
    dependsOn("bundleMonacoEditor")
    from(monacoGeneratedResourceDir) {
        into("")
    }
    dependsOn("prepareMermaidResources")
    from(mermaidGeneratedResourceDir) {
        into("")
    }
    dependsOn("prepareMathJaxResources")
    from(mathJaxGeneratedResourceDir) {
        into("")
    }
    dependsOn("prepareFormatterWebResources")
    from(formatterWebGeneratedResourceDir) {
        into("")
    }
    // Jar slimming. The .icns/.ico are packaging-only inputs that jpackage reads from the
    // source tree, not the jar.
    exclude("guide/**/*.map")
    // NOT excluded, though it looks redundant: search/search_index.js is the offline wrapper
    // (var __index = {...}) around search_index.json, and it is the only way the bundled guide's
    // in-page search can read the index at all. The page is loaded over jar:, where
    // XMLHttpRequest is blocked and a <script> tag is not, so shipping the .json alone leaves
    // the search box dead. (It was excluded while the guide was built with Material, whose
    // search reached the .json through an iframe-worker shim; the Dracula build drops the shim.)
    // Both files ship: the .json is the corpus GuideSearchIndex reads on the Java side, the .js
    // is what the WebView reads — the same pair GuideSearchIndexTranslator already writes into
    // a generated language tree.

    // The DE tree only needs the stemmer for its own language. The rest of the lunr language set
    // is staged for generated translations exclusively from the EN tree
    // (GuideTranslationGenerator.stageAssets), which must therefore keep all of it.
    exclude { details ->
        val path = details.relativePath.pathString
        path.startsWith("guide/de/search/lunr.")
            && !path.endsWith("/lunr.js")
            && !path.endsWith("/lunr.de.js")
            && !path.endsWith("/lunr.stemmer.support.js")
    }
    // tinyseg segments Japanese for lunr and is dead weight next to the German pages, but the
    // EN tree keeps it: that is the tree cloned when the guide is translated into ja at run time.
    exclude("guide/de/search/tinyseg.js")
    exclude("icon/kortty_icon.icns")
    exclude("icon/kortty_icon.ico")
}

// ---- Mermaid diagram and AI-chat MathJax assets -------------------------------
// The complete Mermaid browser bundle is syntax-lowered at build time with the already pinned
// Monaco Node/esbuild workspace because JavaFX 21 WebKit cannot parse the upstream target. Node
// remains a build-only tool. Mermaid and MathJax stay separate runtime resources so each hidden
// WebView extracts only the library it needs.
val mermaidVersion = "13.0.0"
val mermaidSha256 = "b53f1c4cf2da9c6c17fc1f09c47e5468a53df95b946bf971de53fcd675e0400f"
val chatRenderMathJaxVersion = "3.2.2"
val chatRenderMathJaxSha256 = "1b9c0a1c44df864e915690558e72adb9cc5203360daefd385084ced3b6c64c09"

tasks.register("prepareMermaidResources") {
    group = "build"
    description = "Builds the pinned Mermaid browser bundle for the JavaFX-compatible central renderer."
    dependsOn("prepareMonacoWorkspace")
    inputs.property("mermaidVersion", mermaidVersion)
    inputs.property("mermaidSha256", mermaidSha256)
    inputs.property("esbuildVersion", monacoEsbuildVersion)
    inputs.file("src/mermaid/build-mermaid.mjs")
    outputs.dir(mermaidGeneratedResourceDir)
    doLast {
        val outputDir = mermaidGeneratedResourceDir.get().asFile.resolve("mermaid")
        delete(mermaidGeneratedResourceDir)
        outputDir.mkdirs()

        val mermaidTarball = formatterDownloadDir.get().asFile.resolve("mermaid-$mermaidVersion.tgz")
        downloadPinned(
            "https://registry.npmjs.org/mermaid/-/mermaid-$mermaidVersion.tgz",
            mermaidTarball,
            mermaidSha256
        )
        copy {
            from(tarTree(resources.gzip(mermaidTarball)))
            include("package/dist/mermaid.min.js")
            eachFile { path = "mermaid.upstream.min.js" }
            includeEmptyDirs = false
            into(outputDir)
        }
        val upstreamBundle = outputDir.resolve("mermaid.upstream.min.js")
        if (!upstreamBundle.isFile) {
            throw GradleException("mermaid.min.js was not extracted from the Mermaid tarball")
        }
        val outputBundle = outputDir.resolve("mermaid.min.js")
        val esbuildModule = monacoWorkspaceDir.get().asFile.resolve("node_modules/esbuild/lib/main.js")
        runBundledNodeCommand(
            monacoWorkspaceDir.get().asFile,
            monacoNodeExecutable().absolutePath,
            file("src/mermaid/build-mermaid.mjs").absolutePath,
            upstreamBundle.absolutePath,
            outputBundle.absolutePath,
            esbuildModule.absolutePath
        )
        delete(upstreamBundle)
        // Mermaid 13 assigns the global API through a local alias of globalThis.
        if (!outputBundle.isFile || outputBundle.length() < 1_000_000L
            || !outputBundle.readText().contains(".mermaid=")) {
            throw GradleException("JavaFX-compatible Mermaid bundle was not generated correctly")
        }
    }
}

tasks.register("prepareMathJaxResources") {
    group = "build"
    description = "Extracts the pinned MathJax browser bundle for AI-chat math rendering."
    inputs.property("mathJaxVersion", chatRenderMathJaxVersion)
    inputs.property("mathJaxSha256", chatRenderMathJaxSha256)
    outputs.dir(mathJaxGeneratedResourceDir)
    doLast {
        val outputDir = mathJaxGeneratedResourceDir.get().asFile.resolve("chatrender")
        delete(mathJaxGeneratedResourceDir)
        outputDir.mkdirs()

        val mathJaxTarball = formatterDownloadDir.get().asFile.resolve("mathjax-$chatRenderMathJaxVersion.tgz")
        downloadPinned(
            "https://registry.npmjs.org/mathjax/-/mathjax-$chatRenderMathJaxVersion.tgz",
            mathJaxTarball,
            chatRenderMathJaxSha256
        )
        copy {
            from(tarTree(resources.gzip(mathJaxTarball)))
            include("package/es5/tex-svg.js")
            eachFile { path = name }
            includeEmptyDirs = false
            into(outputDir)
        }

        if (!outputDir.resolve("tex-svg.js").isFile) {
            throw GradleException("tex-svg.js was not extracted from the MathJax tarball")
        }
    }
}

// ---- Documentation guide site (MkDocs Material) -------------------------------
// Builds the bilingual, fully-offline guide into build/guide. The build output is
// COMMITTED into the repo under src/main/resources/guide/ (via stageGuideIntoResources)
// and bundled into the app under /guide/** like the bundled Monaco editor, so Help ->
// Anleitung (GuideViewer) always finds it on the classpath without the MkDocs toolchain.
// The same build/guide output is published to GitHub Pages by .github/workflows/docs-site.yml.

val docsVenvDir = layout.projectDirectory.dir(".venv-docs")
val guideSiteOutputDir = layout.buildDirectory.dir("guide")

/** Resolves the docs venv Python (Scripts/python.exe on Windows, bin/python elsewhere), or "python3" if the venv is absent. */
fun docsPythonExecutable(): String {
    val isWindows = System.getProperty("os.name", "").lowercase().contains("win")
    val venvPython = docsVenvDir.asFile.resolve(if (isWindows) "Scripts/python.exe" else "bin/python")
    return if (venvPython.exists()) venvPython.absolutePath else "python3"
}

/** Runs a docs-build command in [workingDirectory] with [extraEnv] applied, streaming its merged output; returns the exit code. */
fun runDocsCommand(workingDirectory: File, extraEnv: Map<String, String>, vararg command: String): Int {
    val builder = ProcessBuilder(command.toList())
        .directory(workingDirectory)
        .redirectErrorStream(true)
    builder.environment().putAll(extraEnv)
    val process = builder.start()
    val output = process.inputStream.bufferedReader().use { it.readText() }
    val exitCode = process.waitFor()
    if (output.isNotBlank()) println(output)
    return exitCode
}

tasks.register("setupDocsVenv") {
    group = "documentation"
    description = "Creates .venv-docs and installs the pinned MkDocs Material toolchain (needs network)."
    val requirements = layout.projectDirectory.file("app-docs/site/requirements.txt").asFile
    inputs.file(requirements)
    outputs.dir(docsVenvDir)
    doLast {
        val venv = docsVenvDir.asFile
        // Resolve the venv interpreter the same way docsPythonExecutable() does so the
        // bootstrap works on Windows (Scripts/python.exe) as well as Unix (bin/python).
        val isWindows = System.getProperty("os.name", "").lowercase().contains("win")
        val py = venv.resolve(if (isWindows) "Scripts/python.exe" else "bin/python")
        if (!py.exists()) {
            val bootstrapPython = if (isWindows) "py" else "python3"
            val rc = runDocsCommand(rootDir, emptyMap(), bootstrapPython, "-m", "venv", venv.absolutePath)
            if (rc != 0) throw GradleException("Could not create .venv-docs (python -m venv failed, exit $rc)")
        }
        var rc = runDocsCommand(rootDir, emptyMap(), py.absolutePath, "-m", "pip", "install", "--quiet", "--upgrade", "pip")
        if (rc != 0) throw GradleException("pip upgrade failed (exit $rc)")
        rc = runDocsCommand(rootDir, emptyMap(), py.absolutePath, "-m", "pip", "install", "--quiet", "-r", requirements.absolutePath)
        if (rc != 0) throw GradleException("pip install of the MkDocs toolchain failed (exit $rc)")
    }
}

tasks.register("buildDocsSite") {
    group = "documentation"
    description = "Builds the bilingual offline guide site into build/guide for the app, including interactive walkthroughs in both languages."
    inputs.dir("app-docs/site/docs")
    // overrides/ now also carries the offline search scripts (search/main.js,
    // search/worker.js), which shadow the ones MkDocs' search plugin ships.
    inputs.dir("app-docs/site/overrides")
    inputs.dir("app-docs/screenshots")
    inputs.file("app-docs/site/mkdocs.yml")
    inputs.file("app-docs/site/mkdocs.en.yml")
    inputs.file("app-docs/site/mkdocs.de.yml")
    inputs.dir("app-docs/diagrams")
    inputs.file("scripts/build-docs-site.py")
    inputs.dir("scripts/doc-mockups")
    inputs.dir("src/main/resources/guide/de/assets/ui")
    inputs.dir("src/main/resources/guide/en/assets/ui")
    // The toolchain shapes the generated HTML (Pygments alone decides how a `"` inside a code
    // block is written), so it belongs in the up-to-date check. Without it, upgrading a pinned
    // package left this task "up to date" against unchanged Markdown, stageGuideIntoResources
    // re-copied the previous build/guide, and docs-autocommit failed on main against a bundle
    // that no rebuild could refresh.
    inputs.file("app-docs/site/requirements.txt")
    inputs.property("version", project.version.toString())
    outputs.dir(guideSiteOutputDir)
    doLast {
        val outDir = guideSiteOutputDir.get().asFile
        delete(outDir)
        val builderScript = rootDir.resolve("scripts/build-docs-site.py")
        val rc = runDocsCommand(
            rootDir,
            mapOf("KORTTY_VERSION" to project.version.toString()),
            docsPythonExecutable(), builderScript.absolutePath, "--bundled"
        )
        if (rc != 0) {
            logger.warn(
                "buildDocsSite: guide build failed or MkDocs unavailable (exit {}). Bundling a placeholder. " +
                    "Run ':setupDocsVenv' then ':buildDocsSite' to bundle the full guide.", rc
            )
            val placeholder = outDir.resolve("en/index.html")
            placeholder.parentFile.mkdirs()
            placeholder.writeText(
                "<!doctype html><html><head><meta charset=\"utf-8\"><title>korTTY Guide</title></head>" +
                    "<body style=\"background:#07111d;color:#e6f3ff;font-family:sans-serif;padding:2rem\">" +
                    "<h1>korTTY Guide</h1><p>The bundled guide was not built in this environment.</p>" +
                    "<p><a style=\"color:#38bdf8\" href=\"https://chardonnay.github.io/korTTY/\">Open the online guide</a></p>" +
                    "</body></html>"
            )
        }
    }
}

// The built guide site is COMMITTED under src/main/resources/guide/ and bundled into
// the app under /guide/** like any other resource, so a normal build (and the packaged
// app) no longer needs the MkDocs toolchain — the GuideViewer always finds a real guide.
// Refresh the committed copy after editing the docs with `./gradlew stageGuideIntoResources`
// (builds the site, then syncs it into the source tree) and commit the resulting diff.
// CI also keeps it in sync: .github/workflows/docs-autocommit.yml rebuilds the guide and
// commits it back when the Markdown sources change, so refreshing it by hand is optional.
val guideResourcesDir = layout.projectDirectory.dir("src/main/resources/guide")

tasks.register("stageGuideIntoResources") {
    group = "documentation"
    description = "Builds the guide and syncs it into src/main/resources/guide so the built docs are committed to the repo."
    dependsOn("buildDocsSite")
    inputs.dir(guideSiteOutputDir)
    outputs.dir(guideResourcesDir)
    doLast {
        val built = guideSiteOutputDir.get().asFile
        val enIndex = built.resolve("en/index.html")
        // Never overwrite the committed guide with the buildDocsSite placeholder (written
        // when MkDocs is unavailable). The placeholder is a hand-written <html> stub with no
        // navigation, so any real theme marker distinguishes it: the Dracula build wraps every
        // page body in <article>, which the placeholder never emits. (Was "md-header" while the
        // site was built with Material — a marker that no longer exists in the output.)
        if (!enIndex.isFile || !enIndex.readText().contains("<article") ||
            !built.resolve("de/assets/ui/flows.js").isFile || !built.resolve("de/index.html").isFile) {
            logger.warn(
                "stageGuideIntoResources: build/guide has no real MkDocs site (placeholder or empty); " +
                    "leaving the committed src/main/resources/guide untouched. " +
                    "Run ':setupDocsVenv' then ':buildDocsSite' to produce the full guide."
            )
            return@doLast
        }
        val dest = guideResourcesDir.asFile
        delete(dest)
        copy {
            from(built)
            into(dest)
            // The sitemap's <lastmod> is the build date, so committing it would make the
            // bundle non-reproducible (docs-autocommit's staleness check on main would fail
            // on any rebuild after midnight UTC). The in-app viewer never reads a sitemap;
            // GitHub Pages publishes its own freshly built copy including one.
            exclude("**/sitemap.xml", "**/sitemap.xml.gz")
        }
        logger.lifecycle("stageGuideIntoResources: synced build/guide -> src/main/resources/guide")
    }
}

tasks.register("copyBundledPerlTidy") {
    group = "build"
    description = "Downloads pinned Perl::Tidy and copies it into the jpackage formatter directory."
    doLast {
        val archive = formatterDownloadDir.get().asFile.resolve("Perl-Tidy-$formatterPerlTidyVersion.tar.gz")
        downloadPinned(
            "https://cpan.metacpan.org/authors/id/S/SH/SHANCOCK/Perl-Tidy-$formatterPerlTidyVersion.tar.gz",
            archive,
            "56a1fc2f1f813e49026a0f284b9209a6b2824620993e7598c85b01c444ff0f64"
        )
        val target = bundledFormatterDir.get().asFile.resolve("perltidy")
        delete(target)
        copy {
            from(tarTree(resources.gzip(archive))) {
                include("Perl-Tidy-$formatterPerlTidyVersion/bin/**")
                include("Perl-Tidy-$formatterPerlTidyVersion/lib/**")
                include("Perl-Tidy-$formatterPerlTidyVersion/COPYING")
                eachFile { stripFirstPathSegment(this) }
                includeEmptyDirs = false
            }
            into(target)
        }
        target.resolve("bin/perltidy").setExecutable(true, false)
    }
}

tasks.register("copyBundledFormatterManifest") {
    group = "build"
    description = "Writes the bundled formatter manifest next to jpackage formatter artifacts."
    doLast {
        val target = bundledFormatterDir.get().asFile.resolve("formatter-manifest.properties")
        target.parentFile.mkdirs()
        target.writeText(
            """
            google-java-format.version=2.0.0
            google-java-format.source=https://central.sonatype.com/artifact/com.google.googlejavaformat/google-java-format/2.0.0
            web-formatter.engine=javafx-web
            shfmt.version=$formatterShfmtVersion
            shfmt.source=https://github.com/mvdan/sh/releases/tag/v$formatterShfmtVersion
            prettier.version=$formatterPrettierVersion
            prettier.source=https://www.npmjs.com/package/prettier/v/$formatterPrettierVersion
            sql-formatter.version=$formatterSqlFormatterVersion
            sql-formatter.source=https://www.npmjs.com/package/sql-formatter/v/$formatterSqlFormatterVersion
            perltidy.version=$formatterPerlTidyVersion
            perltidy.source=https://metacpan.org/dist/Perl-Tidy/view/lib/Perl/Tidy.pod
            """.trimIndent() + "\n"
        )
    }
}

tasks.register("copyBundledFormatters") {
    group = "build"
    description = "Builds the small external formatter payload staged into native packages."
    dependsOn(
        "copyBundledShfmt",
        "copyBundledPerlTidy",
        "copyBundledFormatterManifest"
    )
}

listOf(
    "copyBundledShfmt",
    "copyBundledPerlTidy",
    "copyBundledFormatterManifest"
).forEach { formatterTaskName ->
    tasks.named(formatterTaskName) {
        dependsOn(cleanBundledFormatterDir)
    }
}

// mosh4j release to bundle.
// mosh4jVersion must match Mosh4jTtyConnector.MOSH4J_VERSION (artifact/file-name version, no "v").
// mosh4jReleaseTag must match Mosh4jTtyConnector.MOSH4J_RELEASE_TAG (GitHub tag; carries a leading "v" since 2.0.1).
val mosh4jVersion = "2.0.6"
val mosh4jReleaseTag = "v$mosh4jVersion"
val mosh4jReleaseUrl = "https://github.com/chardonnay/mosh4j/releases/download/$mosh4jReleaseTag"
val mosh4jModules = listOf("protocol", "crypto", "transport", "terminal", "core")
// The protobuf runtime that ships next to the mosh4j jars. Kept as one version value: the download
// URL and the file name are built from it, so a bump cannot leave them disagreeing.
val mosh4jProtobufVersion = "4.37.1"
val mosh4jProtobufJar = "protobuf-java-$mosh4jProtobufVersion.jar"
val mosh4jProtobufSha256 = "fd095d0dfc1823c6278def082433c7d644def7518d81f033f13592b1e3c143b3"
val mosh4jSha256 = mapOf(
    "amd64" to mapOf(
        "core" to "eaf28ef9dbdfefaa4da406f6645649a114a916c9516258d3c62434a1560ac3ca",
        "crypto" to "7732150ac301db66e9c38d71dc9955c33874a84639df321bcfca6387f1f04e02",
        "protocol" to "ee89d439592d1e17e0dd7020ffa76b3dd33a327ff632625b8db8c311fc3825bf",
        "terminal" to "4258e75aca95de36be996e5057d58599194a0cf26a485d2d9e28d422e90145a0",
        "transport" to "f4108c9623b0b1958454005f621164106050a84c6cc83c303456f9001c58e1dd"
    ),
    "arm64" to mapOf(
        "core" to "41bf408556bab22057384d67e86b9eb0c7af82cf7615b160f7710d894ab6da25",
        "crypto" to "9aecbda36660c72663a66fa84cba3412edd37e5c58a40ab9538fe08f6617d290",
        "protocol" to "7d339e7c1579986408b6cc3bc76a5e578151c181a772e239a701cac25381a452",
        "terminal" to "a71acd24ca0b4480fe1289f4eccf4ef2d6a82256d6afdbb50576b0e0903424b4",
        "transport" to "ba9a77d594eada8497d210bb80bfd391b3331e06689760c8ba7b78c144ac81b8"
    )
)

fun mosh4jArch(): String = when (System.getProperty("os.arch", "").lowercase()) {
    "aarch64", "arm64" -> "arm64"
    else -> "amd64"
}

tasks.register("copyMosh4jBundled") {
    group = "build"
    description = "Downloads the current mosh4j release into an isolated native-package staging directory."
    inputs.property("version", mosh4jVersion)
    inputs.property("architecture", mosh4jArch())
    inputs.property("artifactSha256", mosh4jSha256)
    inputs.property("protobufSha256", mosh4jProtobufSha256)
    outputs.dir(bundledMosh4jDir)
    doLast {
        val arch = mosh4jArch()
        val mosh4jBase = bundledMosh4jDir.get().asFile
        delete(mosh4jBase)
        val releaseDir = mosh4jBase.resolve("release-$mosh4jVersion-$arch")
        val depsDir = mosh4jBase.resolve("deps")
        releaseDir.mkdirs()
        depsDir.mkdirs()
        val checksums = mosh4jSha256[arch]
            ?: throw GradleException("No mosh4j checksum set for architecture $arch")
        val artifacts = mutableListOf<Triple<String, java.io.File, String>>()
        for (module in mosh4jModules) {
            val jar = "mosh4j-$module-$mosh4jVersion-$arch.jar"
            val checksum = checksums[module]
                ?: throw GradleException("No mosh4j checksum for $module/$arch")
            artifacts.add(Triple("$mosh4jReleaseUrl/$jar", releaseDir.resolve(jar), checksum))
        }
        // bcprov is already a top-level application dependency. Mosh's parent-first classloader
        // reuses it, avoiding an otherwise byte-identical 8.5 MiB copy in every native package.
        artifacts.add(Triple(
            "https://repo1.maven.org/maven2/com/google/protobuf/protobuf-java/$mosh4jProtobufVersion/$mosh4jProtobufJar",
            depsDir.resolve(mosh4jProtobufJar),
            mosh4jProtobufSha256
        ))
        for ((url, file, checksum) in artifacts) {
            downloadPinned(url, file, checksum)
            try {
                if (zipTree(file).matching { include("**/*.class") }.files.isEmpty()) {
                    throw GradleException("Downloaded JAR contains no classes: ${file.name}")
                }
            } catch (failure: Exception) {
                throw GradleException("Downloaded artifact is not a valid JAR: ${file.name}", failure)
            }
        }
    }
}

/** One multi-platform runtime jar whose foreign natives get stripped for the target platform. */
data class SlimJarSpec(
    val label: String,
    val jarPattern: Regex,
    /** Entry-path predicate: is this jar entry a native binary at all (any platform)? */
    val isNative: (String) -> Boolean,
    /** Target-platform prefix; native entries outside it are dropped. */
    val keepPrefix: String,
    /** Jar-relative path of a universal macOS dylib needing lipo-thin + ad-hoc re-sign. */
    val macUniversalDylib: String? = null
)

// Single source of truth for prepareSlimRuntimeJars AND verifyJpackageStaging, so the strip
// rules and the staging assertions can never drift apart.
fun slimJarSpecs(arch: String): List<SlimJarSpec> {
    val jnaPrefix = when {
        isMac && arch == "arm64" -> "com/sun/jna/darwin-aarch64/"
        isMac && arch == "x64" -> "com/sun/jna/darwin-x86-64/"
        isLinux && arch == "arm64" -> "com/sun/jna/linux-aarch64/"
        isLinux && arch == "x64" -> "com/sun/jna/linux-x86-64/"
        isWindows && arch == "arm64" -> "com/sun/jna/win32-aarch64/"
        isWindows && arch == "x64" -> "com/sun/jna/win32-x86-64/"
        else -> throw GradleException("No JNA native mapping for $osName/$arch")
    }
    val ptyPrefix = when {
        isMac -> "resources/com/pty4j/native/darwin/"
        isLinux && arch == "arm64" -> "resources/com/pty4j/native/linux/aarch64/"
        isLinux && arch == "x64" -> "resources/com/pty4j/native/linux/x86-64/"
        isWindows && arch == "arm64" -> "resources/com/pty4j/native/win/aarch64/"
        isWindows && arch == "x64" -> "resources/com/pty4j/native/win/x86-64/"
        else -> throw GradleException("No pty4j native mapping for $osName/$arch")
    }
    // zstd-jni names architectures asymmetrically: darwin uses x86_64, linux/win use amd64.
    val zstdPrefix = when {
        isMac && arch == "arm64" -> "darwin/aarch64/"
        isMac && arch == "x64" -> "darwin/x86_64/"
        isLinux && arch == "arm64" -> "linux/aarch64/"
        isLinux && arch == "x64" -> "linux/amd64/"
        isWindows && arch == "arm64" -> "win/aarch64/"
        isWindows && arch == "x64" -> "win/amd64/"
        else -> throw GradleException("No zstd-jni native mapping for $osName/$arch")
    }
    val serialPrefix = when {
        isMac && arch == "arm64" -> "OSX/aarch64/"
        isMac && arch == "x64" -> "OSX/x86_64/"
        isLinux && arch == "arm64" -> "Linux/armv8_64/"
        isLinux && arch == "x64" -> "Linux/x86_64/"
        isWindows && arch == "arm64" -> "Windows/aarch64/"
        isWindows && arch == "x64" -> "Windows/x86_64/"
        else -> throw GradleException("No jSerialComm native mapping for $osName/$arch")
    }
    return listOf(
        SlimJarSpec(
            "JNA",
            Regex("jna-[0-9].*\\.jar"),
            { path -> path.matches(Regex("com/sun/jna/[^/]+/(?:lib)?jnidispatch\\..+")) },
            jnaPrefix
        ),
        SlimJarSpec(
            "pty4j",
            Regex("pty4j-[0-9].*\\.jar"),
            { path -> path.startsWith("resources/com/pty4j/native/") },
            ptyPrefix,
            macUniversalDylib = "resources/com/pty4j/native/darwin/libpty.dylib"
        ),
        SlimJarSpec(
            "zstd-jni",
            Regex("zstd-jni-[0-9].*\\.jar"),
            { path -> path.matches(Regex("(?:aix|darwin|freebsd|linux|win)/[^/]+/libzstd-jni-.+")) },
            zstdPrefix
            // zstd-jni ships single-arch dylibs — no lipo needed; the Developer-ID signature is
            // applied later by signMacBundledNativeLibraries via macNativeJarPatterns.
        ),
        SlimJarSpec(
            "jSerialComm",
            Regex("jSerialComm-[0-9].*\\.jar"),
            { path -> path.matches(Regex("[A-Za-z]+/[^/]+/(?:lib)?jSerialComm\\.(?:dll|so|jnilib)")) },
            serialPrefix
            // Single-arch natives as well; signed later through macNativeJarPatterns like zstd-jni.
        )
    )
}

tasks.register("prepareSlimRuntimeJars") {
    group = "build"
    description = "Repackages JNA, pty4j, zstd-jni and jSerialComm with only the native binaries for the target OS/architecture."
    inputs.files(configurations.runtimeClasspath)
    inputs.property("targetOs", osName)
    inputs.property("targetArch", formatterArch())
    outputs.dir(slimRuntimeJarDir)
    doLast {
        val outputDir = slimRuntimeJarDir.get().asFile
        delete(outputDir)
        outputDir.mkdirs()

        val arch = formatterArch()
        val specs = slimJarSpecs(arch)
        val runtimeJars = configurations.runtimeClasspath.get().files.filter { it.extension == "jar" }

        specs.forEach { spec ->
            val sourceJar = runtimeJars.singleOrNull { spec.jarPattern.matches(it.name) }
                ?: throw GradleException("Could not resolve the ${spec.label} runtime JAR")
            val unpackDir = layout.buildDirectory.get().asFile.resolve("tmp/slim-runtime-jars/${sourceJar.nameWithoutExtension}")
            delete(unpackDir)
            unpackDir.mkdirs()
            copy {
                from(zipTree(sourceJar))
                into(unpackDir)
                includeEmptyDirs = false
                eachFile {
                    if (spec.isNative(path) && !path.startsWith(spec.keepPrefix)) {
                        exclude()
                    }
                }
            }
            if (isMac && spec.macUniversalDylib != null) {
                val universal = unpackDir.resolve(spec.macUniversalDylib)
                val thinned = universal.resolveSibling(universal.nameWithoutExtension + ".thin.dylib")
                val lipoArch = if (arch == "arm64") "arm64" else "x86_64"
                val lipo = ProcessBuilder(
                    "lipo", universal.absolutePath, "-thin", lipoArch, "-output", thinned.absolutePath
                ).directory(project.rootDir).inheritIO().start()
                if (lipo.waitFor() != 0) {
                    throw GradleException("Could not thin ${spec.label} ${universal.name} to $lipoArch")
                }
                Files.move(
                    thinned.toPath(),
                    universal.toPath(),
                    StandardCopyOption.REPLACE_EXISTING
                )
                val adHocSign = ProcessBuilder("codesign", "--force", "--sign", "-", universal.absolutePath)
                    .directory(project.rootDir).inheritIO().start()
                if (adHocSign.waitFor() != 0) {
                    throw GradleException("Could not ad-hoc sign thinned ${spec.label} ${universal.name}")
                }
            }
            val nativeFiles = unpackDir.walkTopDown()
                .filter { file ->
                    file.isFile && file.extension.lowercase() in setOf("dll", "exe", "so", "dylib", "jnilib") &&
                        spec.isNative(file.relativeTo(unpackDir).invariantSeparatorsPath)
                }
                .toList()
            if (nativeFiles.isEmpty()) {
                throw GradleException("No target native binaries remained in ${sourceJar.name}")
            }
            nativeFiles.forEach { validateNativeArchitecture(it, arch) }
            val targetJar = outputDir.resolve(sourceJar.name)
            ant.withGroovyBuilder {
                "zip"("destfile" to targetJar.absolutePath, "basedir" to unpackDir.absolutePath)
            }
            delete(unpackDir)
        }

        specs.forEach { spec ->
            val slimJar = outputDir.listFiles()?.singleOrNull { spec.jarPattern.matches(it.name) }
                ?: throw GradleException("Slim ${spec.label} JAR was not created")
            if (!zipTree(slimJar).matching { include("${spec.keepPrefix}*") }.files.any()) {
                throw GradleException("Slim ${spec.label} JAR does not contain ${spec.keepPrefix}")
            }
        }
    }
}

// Deterministically assemble the complete jpackage input in one final Sync operation so stale dependency versions,
// formatter runtimes and old mosh architectures can never leak into an incremental package.
tasks.register<Sync>("prepareJpackage") {
    group = "build"
    description = "Deterministically assembles a clean, target-specific jpackage input directory."
    dependsOn(
        tasks.jar,
        "copyBundledFormatters",
        "copyMosh4jBundled",
        "prepareSlimRuntimeJars"
    )
    into(jpackageInput.map { it.dir("libs") })
    from(configurations.runtimeClasspath) {
        exclude { details ->
            details.file.name.matches(Regex("jna-[0-9].*\\.jar")) ||
                details.file.name.matches(Regex("pty4j-[0-9].*\\.jar")) ||
                details.file.name.matches(Regex("zstd-jni-[0-9].*\\.jar")) ||
                details.file.name.matches(Regex("jSerialComm-[0-9].*\\.jar"))
        }
    }
    from(tasks.jar.map { it.archiveFile })
    from(layout.projectDirectory.file("LICENSE")) {
        rename { "LICENSE-korTTY" }
    }
    from(slimRuntimeJarDir)
    from(bundledFormatterDir) {
        into("formatters")
    }
    from(bundledMosh4jDir) {
        into("mosh4j")
        include("release-$mosh4jVersion-${mosh4jArch()}/**")
        include("deps/$mosh4jProtobufJar")
    }
    // Enterprise policy template: ships as policy/kortty-policy.toml.example next to the app jar
    // (nothing is active by default — admins copy it to kortty-policy.toml in the same folder,
    // which is exactly where PolicyLocator looks).
    from("package/policy") {
        into("policy")
    }
    doLast {
        val libsDir = jpackageInput.get().asFile.resolve("libs")
        val forbidden = listOf(
            libsDir.resolve("formatters/node"),
            libsDir.resolve("formatters/prettier"),
            libsDir.resolve("formatters/sql-formatter"),
            libsDir.resolve("mosh4j/deps/bcprov-jdk18on-1.86.jar")
        ).filter { it.exists() }
        if (forbidden.isNotEmpty()) {
            throw GradleException("Oversized or duplicate package inputs remain: ${forbidden.joinToString()}")
        }
    }
}

// macOS signing configuration. Read unconditionally (not just under `if (isMac)` below) so the
// staging verification can tell a signed release build apart from a local adhoc one.
val macSignEnabled = (findProperty("kortty.macos.sign") as String?)?.toBoolean() == true
val macSigningIdentity = (findProperty("kortty.macos.signingIdentity") as String?)?.trim()
val macSigningKeychain = (findProperty("kortty.macos.signingKeychain") as String?)?.trim()

// Guards the macOS signing trap documented at javaFxVersion: JavaFX ships its natives INSIDE the
// jars, and korTTY must ship them exactly as Gluon signed them. Re-signing libjfxwebkit.dylib with
// our Developer ID and `--options runtime` kills JavaScriptCore's JIT — the WebView boots, then the
// process is SIGKILLed the instant JS executes, with no crash report (commit 269ac8ea).
//
// Note what is NOT the signal here: Gluon's own signatures already carry flags=0x10000(runtime)
// and work fine, so the hardened-runtime bit alone proves nothing. The regression is korTTY
// re-signing these dylibs at all (adding javafx-*.jar to macNativeJarPatterns), so that is what
// this asserts — byte-identity with the resolved artifact, plus a codesign read that no bundled
// JavaFX native carries our signature. It also rejects an upstream dylib that is merely adhoc-signed
// (see assertGluonSignedJavaFxNative), which is what some Gluon patch releases ship.
fun verifyBundledJavaFxNativeSignatures(libsDir: File) {
    val javaFxJarPattern = Regex("""^javafx-[\w.\-]+\.jar$""")
    val stagedJars = libsDir.listFiles()
        ?.filter { it.isFile && javaFxJarPattern.matches(it.name) }
        ?.sortedBy { it.name }
        .orEmpty()
    if (stagedJars.isEmpty()) {
        throw GradleException("No bundled JavaFX JARs found in ${libsDir.absolutePath}.")
    }

    val resolvedArtifacts = configurations.runtimeClasspath.get().files.associateBy { it.name }
    val workDir = layout.buildDirectory.get().asFile.resolve("verification/javafx-signatures")
    delete(workDir)

    val ourTeamId = macSigningIdentity?.let { Regex("""\(([A-Z0-9]{10})\)""").find(it)?.groupValues?.get(1) }

    stagedJars.forEach { stagedJar ->
        val resolvedJar = resolvedArtifacts[stagedJar.name]
            ?: throw GradleException(
                "Cannot verify ${stagedJar.name}: no artifact of that name on the runtime classpath.")
        val resolvedCrcs = ZipFile(resolvedJar).use { archive ->
            archive.entries().asSequence()
                .filter { !it.isDirectory && it.name.endsWith(".dylib") }
                .associate { it.name to it.crc }
        }

        ZipFile(stagedJar).use { archive ->
            archive.entries().asSequence()
                .filter { !it.isDirectory && it.name.endsWith(".dylib") }
                .forEach { entry ->
                    if (resolvedCrcs[entry.name] != entry.crc) {
                        throw GradleException(
                            "Bundled JavaFX native ${entry.name} in ${stagedJar.name} no longer matches " +
                                "${resolvedJar.absolutePath}. JavaFX dylibs must ship with Gluon's original " +
                                "signature: re-signing them with `--options runtime` kills JavaScriptCore's " +
                                "JIT, so the WebView is SIGKILLed the instant JS runs. See javaFxVersion and " +
                                "macNativeJarPatterns.")
                    }

                    val dylib = workDir.resolve(stagedJar.nameWithoutExtension).resolve(entry.name)
                    dylib.parentFile.mkdirs()
                    archive.getInputStream(entry).use { input ->
                        Files.copy(input, dylib.toPath(), StandardCopyOption.REPLACE_EXISTING)
                    }

                    val signature = assertGluonSignedJavaFxNative(dylib, entry.name, stagedJar.name)
                    val authorities = Regex("""^Authority=(.*)$""", RegexOption.MULTILINE)
                        .findAll(signature).map { it.groupValues[1].trim() }.toList()
                    val teamId = Regex("""^TeamIdentifier=(.*)$""", RegexOption.MULTILINE)
                        .find(signature)?.groupValues?.get(1)?.trim()
                    val flags = Regex("""\bflags=(\S+)""").find(signature)?.groupValues?.get(1) ?: "unknown"

                    if (authorities.any { it == macSigningIdentity } || (ourTeamId != null && teamId == ourTeamId)) {
                        throw GradleException(
                            "Bundled JavaFX native ${entry.name} in ${stagedJar.name} was re-signed with " +
                                "korTTY's own signing identity (team $teamId, flags $flags). Re-signing " +
                                "JavaFX with `--options runtime` kills JavaScriptCore's JIT: the WebView " +
                                "boots and the app is SIGKILLed the instant JS executes, with no crash " +
                                "report. Remove javafx-*.jar from macNativeJarPatterns. See javaFxVersion.")
                    }

                    println("JavaFX native ${entry.name} (${stagedJar.name}): upstream signature intact " +
                        "(team ${teamId ?: "none"}, flags $flags).")
                }
        }
    }

    delete(workDir)
}

fun terminateProcessTree(process: Process) {
    val descendants = process.descendants().toList().asReversed()
    descendants.forEach { handle -> if (handle.isAlive) handle.destroy() }
    process.destroy()
    if (!process.waitFor(5, TimeUnit.SECONDS)) {
        descendants.forEach { handle -> if (handle.isAlive) handle.destroyForcibly() }
        process.destroyForcibly()
        process.waitFor(5, TimeUnit.SECONDS)
    }
}

/** Runs a native helper without ever blocking Gradle indefinitely. A null exit code means timeout. */
fun runBoundedProcess(
    command: List<String>,
    timeoutSeconds: Long,
    logFile: File,
    standardInput: String? = null
): Int? {
    logFile.parentFile.mkdirs()
    Files.deleteIfExists(logFile.toPath())
    val process = ProcessBuilder(command)
        .directory(project.rootDir)
        .redirectErrorStream(true)
        .redirectOutput(logFile)
        .start()
    runCatching {
        process.outputStream.bufferedWriter().use { writer ->
            if (standardInput != null) {
                writer.write(standardInput)
                writer.flush()
            }
        }
    }
    if (!process.waitFor(timeoutSeconds, TimeUnit.SECONDS)) {
        terminateProcessTree(process)
        return null
    }
    return process.exitValue()
}

fun processLog(logFile: File): String = runCatching {
    if (logFile.isFile) logFile.readText().trim() else ""
}.getOrElse { error -> "Could not read ${logFile.name}: ${error.message}" }

fun deleteEmptyMountPoint(mountPoint: File): Boolean {
    if (!mountPoint.exists()) {
        return true
    }
    val entries = mountPoint.list() ?: return false
    if (entries.isNotEmpty()) {
        return false
    }
    return runCatching { Files.deleteIfExists(mountPoint.toPath()); true }.getOrDefault(false)
}

fun detachDmgMount(mountPoint: File, force: Boolean, logFile: File): Pair<Int?, String> {
    val command = mutableListOf("hdiutil", "detach", mountPoint.absolutePath, "-quiet")
    if (force) {
        command += "-force"
    }
    val exitCode = runBoundedProcess(command, 30, logFile)
    return exitCode to processLog(logFile)
}

fun attachDmgForVerification(dmgFile: File): File {
    val verificationDir = layout.buildDirectory.get().asFile.resolve("verification")
    verificationDir.mkdirs()
    val diagnostics = mutableListOf<String>()

    for (attempt in 1..2) {
        val mountPoint = Files.createTempDirectory(verificationDir.toPath(), "dmg-mount-").toFile()
        val attachLog = verificationDir.resolve("dmg-attach-attempt-$attempt.log")
        println("Mounting ${dmgFile.name} for verification (attempt $attempt of 2).")
        val exitCode = runBoundedProcess(
            // jpackage embeds LICENSE in the DMG. CI has no terminal, so send the affirmative
            // response to that known project-license prompt through hdiutil's dedicated stdin.
            listOf(
                "hdiutil", "attach", dmgFile.absolutePath,
                "-readonly", "-nobrowse", "-noautoopen", "-noautofsck", "-owners", "off",
                "-verify", "-mountpoint", mountPoint.absolutePath
            ),
            90,
            attachLog,
            standardInput = "Y\n"
        )
        val attachOutput = processLog(attachLog)
        if (exitCode == 0) {
            println("DMG attach succeeded on attempt $attempt at ${mountPoint.absolutePath}.")
            return mountPoint
        }

        diagnostics += buildString {
            append("Attempt $attempt ")
            append(if (exitCode == null) "timed out after 90 seconds" else "exited with $exitCode")
            if (attachOutput.isNotEmpty()) append(":\n$attachOutput")
        }

        val cleanupLog = verificationDir.resolve("dmg-attach-cleanup-attempt-$attempt.log")
        val (_, cleanupOutput) = detachDmgMount(mountPoint, true, cleanupLog)
        if (!deleteEmptyMountPoint(mountPoint)) {
            throw GradleException(
                "Could not safely clean up ${mountPoint.absolutePath} after a failed DMG attach. " +
                    "The path is still mounted or non-empty, so no retry will run.\n" +
                    diagnostics.joinToString("\n\n") +
                    (if (cleanupOutput.isEmpty()) "" else "\n\nDetach output:\n$cleanupOutput")
            )
        }
        if (attempt == 1) {
            Thread.sleep(2_000)
        }
    }

    throw GradleException(
        "Could not mount ${dmgFile.name} for verification after two bounded attempts:\n" +
            diagnostics.joinToString("\n\n")
    )
}

/**
 * Proves the app inside a built DMG is the very image that was verified outside it — the gap that
 * let a broken signature reach Apple's notary as the last step of a release (issue #245).
 *
 * <p>Mounts the DMG read-only, verifies the bundle's signature, and compares its code-directory
 * hash with the source app image. The CDHash is the seal over the whole bundle, so an equal hash
 * means the notarized app and the shipped app are the same code — which is also why stapling
 * survives: the ticket is not part of the seal.</p>
 */
fun verifyDmgAppImage(dmgFile: File, sourceAppImage: File) {
    val mountPoint = attachDmgForVerification(dmgFile)

    try {
        val app = mountPoint.resolve(sourceAppImage.name)
        if (!app.isDirectory) {
            throw GradleException(
                "${dmgFile.name} does not contain ${sourceAppImage.name}: " +
                    "${mountPoint.list()?.joinToString().orEmpty()}")
        }

        val verify = ProcessBuilder("codesign", "--verify", "--deep", "--strict", "--verbose=2", app.absolutePath)
            .redirectErrorStream(true).start()
        val verifyOutput = verify.inputStream.bufferedReader().use { it.readText() }
        if (verify.waitFor() != 0) {
            throw GradleException(
                "The app inside ${dmgFile.name} fails signature verification — this is exactly what " +
                    "Apple's notary rejects, caught here instead of minutes later:\n$verifyOutput")
        }

        val shippedPayload = bundlePayloadHash(app)
        val verifiedPayload = bundlePayloadHash(sourceAppImage)
        if (shippedPayload != verifiedPayload) {
            throw GradleException(
                "The payload inside ${dmgFile.name} differs from ${sourceAppImage.absolutePath} " +
                    "($shippedPayload vs $verifiedPayload). The DMG must carry the app image that was " +
                    "built and verified, not a second build of it.")
        }

        // The signature itself is fresh (jpackage re-signs its copy), so assert it is ours rather
        // than the ad-hoc fallback — an ad-hoc signature is what the notary rejects outright.
        val shippedSignature = readCodesignDescription(app).orEmpty()
        val sourceSignature = readCodesignDescription(sourceAppImage).orEmpty()
        val authorityOf = { text: String ->
            Regex("""^Authority=(.*)$""", RegexOption.MULTILINE).find(text)?.groupValues?.get(1)?.trim()
        }
        val shippedAuthority = authorityOf(shippedSignature)
        if (shippedAuthority != authorityOf(sourceSignature)) {
            throw GradleException(
                "The app inside ${dmgFile.name} is signed by \"${shippedAuthority ?: "nobody"}\" while the " +
                    "verified image carries \"${authorityOf(sourceSignature) ?: "nobody"}\". jpackage falls back " +
                    "to an ad-hoc signature when it gets no identity, and the notary rejects that.")
        }

        val staple = ProcessBuilder("xcrun", "stapler", "validate", app.absolutePath)
            .redirectErrorStream(true).start()
        staple.inputStream.bufferedReader().use { it.readText() }
        val stapled = staple.waitFor() == 0
        println("DMG check: ${sourceAppImage.name} inside ${dmgFile.name} verifies, payload matches " +
            "the built image ($shippedPayload), signed by ${shippedAuthority ?: "ad-hoc"}" +
            (if (stapled) ", notarization ticket stapled." else "."))
    } finally {
        val verificationDir = layout.buildDirectory.get().asFile.resolve("verification")
        val normalLog = verificationDir.resolve("dmg-detach-${mountPoint.name}.log")
        var (exitCode, output) = detachDmgMount(mountPoint, false, normalLog)
        if (exitCode != 0) {
            val forceLog = verificationDir.resolve("dmg-detach-force-${mountPoint.name}.log")
            val forced = detachDmgMount(mountPoint, true, forceLog)
            exitCode = forced.first
            output = listOf(output, forced.second).filter { it.isNotEmpty() }.joinToString("\n")
        }
        if (exitCode != 0 || !deleteEmptyMountPoint(mountPoint)) {
            val state = if (exitCode == null) "timed out after 30 seconds" else "exited with $exitCode"
            throw GradleException(
                "Could not safely detach ${mountPoint.absolutePath}: hdiutil $state. " +
                    "The mount point was left intact to avoid deleting through a mounted DMG." +
                    (if (output.isEmpty()) "" else "\n$output")
            )
        }
    }
}

/**
 * A hash over everything in an app bundle except its signature and jpackage's own bookkeeping.
 *
 * <p>The CDHash cannot serve here: jpackage rewrites {@code Contents/app/.jpackage.xml} into a
 * {@code .package} marker when it packages an image into a DMG, and re-signs afterwards, so the
 * seal necessarily differs. What must not differ is the payload — every class, native library and
 * resource the user runs.</p>
 */
fun bundlePayloadHash(bundle: File): String {
    // Contents/MacOS/kortty-cli and kortty-session-worker are ignored for exactly the reason
    // Contents/MacOS/korTTY is: jpackage re-signs the app image it copies into the DMG, and every
    // further Mach-O in the same directory is in the same position. Its architecture set is asserted separately in build-release.yml.
    val ignored = setOf("Contents/app/.jpackage.xml", "Contents/app/.package",
        "Contents/MacOS/korTTY", "Contents/MacOS/kortty-cli", "Contents/MacOS/kortty-session-worker")
    val digest = MessageDigest.getInstance("SHA-256")
    bundle.walkTopDown()
        .filter { it.isFile && !Files.isSymbolicLink(it.toPath()) }
        .map { bundle.toPath().relativize(it.toPath()).toString() to it }
        .filter { (relative, _) -> relative !in ignored && !relative.startsWith("Contents/_CodeSignature/") }
        .sortedBy { (relative, _) -> relative }
        .forEach { (relative, file) ->
            digest.update(relative.toByteArray())
            file.inputStream().use { stream ->
                val buffer = ByteArray(1 shl 16)
                while (true) {
                    val read = stream.read(buffer)
                    if (read <= 0) break
                    digest.update(buffer, 0, read)
                }
            }
        }
    return digest.digest().joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }.take(16)
}

/**
 * Asserts one JavaFX dylib still carries Gluon's upstream Developer-ID signature — a named authority
 * plus a secure timestamp, never an adhoc/linker-signed one. korTTY ships these dylibs untouched
 * (see javaFxVersion), so an adhoc patch release cannot be notarized and cannot be rescued by
 * re-signing either: our own `--options runtime` signature kills JavaScriptCore's JIT.
 * Returns the `codesign -dvvv` output so callers can assert further on it.
 */
fun assertGluonSignedJavaFxNative(dylib: File, entryName: String, where: String): String {
    val signature = readCodesignDescription(dylib)
        ?: throw GradleException(
            "JavaFX native $entryName in $where carries no code signature at all. It must ship with " +
                "Gluon's Developer ID signature — an unsigned dylib fails notarization, and re-signing " +
                "it here would kill the WebView's JIT. See javaFxVersion.")
    val flags = Regex("""\bflags=(\S+)""").find(signature)?.groupValues?.get(1) ?: "unknown"
    val authorities = Regex("""^Authority=(.*)$""", RegexOption.MULTILINE)
        .findAll(signature).map { it.groupValues[1].trim() }.toList()
    val timestamp = Regex("""^Timestamp=(.*)$""", RegexOption.MULTILINE)
        .find(signature)?.groupValues?.get(1)?.trim()

    if (flags.contains("adhoc") || authorities.isEmpty() || timestamp.isNullOrEmpty()) {
        throw GradleException(
            "JavaFX native $entryName in $where is not Developer-ID signed by Gluon (flags=$flags, " +
                "authority=${authorities.firstOrNull() ?: "none"}, timestamp=${timestamp ?: "none"}). " +
                "Apple's notary rejects adhoc/linker-signed nested code, and re-signing it is not the " +
                "way out — `--options runtime` on the JavaFX dylibs kills JavaScriptCore's JIT (SIGKILL " +
                "on the first JS execution, no crash report). Gluon ships some patch releases this way " +
                "(21.0.2, 21.0.11 at the time of writing): pick a JavaFX patch that is properly signed. " +
                "See javaFxVersion.")
    }
    return signature
}

/** Returns `codesign -dvvv` output for a Mach-O file, or null when it carries no signature. */
fun readCodesignDescription(file: File): String? {
    val process = ProcessBuilder("codesign", "-dvvv", file.absolutePath)
        .redirectErrorStream(true)
        .start()
    val output = process.inputStream.bufferedReader().use { it.readText() }
    return if (process.waitFor() == 0) output else null
}

val jpackageStagingVerificationNonce = layout.buildDirectory.file("verification/jpackage-staging-seed.txt")

val seedStaleJpackageInput = tasks.register("seedStaleJpackageInput") {
    group = "verification"
    description = "Seeds obsolete package-input files for the staging-cleanliness regression test."
    doLast {
        val nonce = jpackageStagingVerificationNonce.get().asFile
        nonce.parentFile.mkdirs()
        nonce.writeText(System.nanoTime().toString())

        val libs = jpackageInput.get().asFile.resolve("libs")
        listOf(
            libs.resolve("obsolete-dependency-0.0.jar"),
            libs.resolve("formatters/node/bin/node"),
            libs.resolve("mosh4j/release-0.0.0-amd64/obsolete.jar"),
            libs.resolve("mosh4j/deps/bcprov-jdk18on-0.0.jar")
        ).forEach { marker ->
            marker.parentFile.mkdirs()
            marker.writeText("stale package input")
        }
    }
}

tasks.named("prepareJpackage") {
    mustRunAfter(seedStaleJpackageInput)
    inputs.file(jpackageStagingVerificationNonce)
        .withPropertyName("stagingVerificationNonce")
        .optional()
}

val verifyJpackageStaging = tasks.register("verifyJpackageStaging") {
    group = "verification"
    description = "Verifies that jpackage staging removes stale files and carries only target natives."
    dependsOn(seedStaleJpackageInput, "prepareJpackage", verifyJavaFxDependencyAlignment)
    doLast {
        val libs = jpackageInput.get().asFile.resolve("libs")
        val forbidden = libs.walkTopDown().filter { file ->
            val relative = file.relativeTo(libs).invariantSeparatorsPath.lowercase()
            file.isFile && (
                relative.contains("obsolete") || relative.contains("formatters/node/") ||
                    relative.contains("formatters/prettier/") || relative.contains("formatters/sql-formatter/") ||
                    relative.contains("mosh4j/deps/bcprov") || file.name.contains("junit", ignoreCase = true) ||
                    file.name.contains("javafx-fxml", ignoreCase = true)
            )
        }.toList()
        if (forbidden.isNotEmpty()) {
            throw GradleException("Stale/forbidden jpackage inputs remain: ${forbidden.joinToString()}")
        }
        val moshReleaseDirs = libs.resolve("mosh4j").listFiles()
            ?.filter { it.isDirectory && it.name.startsWith("release-") }
            .orEmpty()
        if (moshReleaseDirs.map { it.name } != listOf("release-$mosh4jVersion-${mosh4jArch()}")) {
            throw GradleException("jpackage staging contains unexpected mosh4j releases: $moshReleaseDirs")
        }
        slimJarSpecs(formatterArch()).forEach { spec ->
            val jar = libs.listFiles()?.singleOrNull { spec.jarPattern.matches(it.name) }
                ?: throw GradleException(
                    "jpackage staging must contain exactly one slim ${spec.label} JAR")
            ZipFile(jar).use { archive ->
                val nativeEntries = archive.entries().asSequence()
                    .filter { !it.isDirectory }
                    .map { it.name }
                    .filter { name -> spec.isNative(name) }
                    .toList()
                if (nativeEntries.isEmpty() || nativeEntries.any { !it.startsWith(spec.keepPrefix) }) {
                    throw GradleException("${jar.name} contains foreign native entries: $nativeEntries")
                }
            }
        }
        // macOS release builds only: local builds are adhoc-signed, so there is nothing to compare
        // and codesign would only report the ad-hoc signature jpackage applies later anyway.
        if (isMac && macSignEnabled) {
            verifyBundledJavaFxNativeSignatures(libs)
        }
    }
}

// ---- jlink runtime image ------------------------------------------------------
// Keep a complete base runtime for classpath apps and include extended locale data.
// Without java.xml, logback initialization can fail at startup (org.xml.sax.InputSource).
// jdk.jsobject provides netscape.javascript.JSObject, which JavaFX WebView's native WebKit
// resolves via FindClass to marshal JS->Java. The compile-time jdk-jsobject artifact does NOT
// bundle it, and jlink drops it by default, so without this every Monaco editor that returns
// a JSObject crashes the JVM in JNI get_method_id (NULL class / NoClassDefFoundError) on macOS.
// jdk.management provides com.sun.management.OperatingSystemMXBean, which the JVM-resource
// relaunch (Launcher/JvmRelauncher) uses to size the heap from physical RAM.
val runtimeModules = "java.base,java.desktop,java.logging,java.management,java.naming," +
    "java.net.http,java.prefs,java.rmi,java.security.jgss,java.sql,java.xml,jdk.compiler," +
    "jdk.crypto.ec,jdk.jsobject,jdk.localedata,jdk.management,jdk.unsupported"
// Shrink the jlink runtime image. When jpackage runs jlink itself, --jlink-options REPLACES its
// defaults (--strip-native-commands --strip-debug --no-man-pages --no-header-files), so they are
// re-stated before the additions. zip-6 roughly halves lib/modules; --include-locales keeps
// exactly the app's UI locales (LanguageManager.SUPPORTED_LOCALES) instead of all of
// jdk.localedata — other OS locales fall back to English date/number formats.
val runtimeJlinkOptions = listOf(
    "--strip-native-commands", "--strip-debug", "--no-man-pages", "--no-header-files",
    "--compress=zip-6", "--include-locales=en,de,it,es,pt,fr,hr,nl")

// Building the runtime image ourselves (instead of letting each jpackage invocation run jlink)
// exists for exactly one reason: jdk.compiler drags javac's historical-API database lib/ct.sym
// (~10.4 MiB) into the image, it is never read at runtime, and jlink has no flag to exclude it.
// jpackage rejects --runtime-image combined with --add-modules/--jlink-options, so the two code
// paths below are fed from the same runtimeModules/runtimeJlinkOptions and cannot drift.
// Rollback switch (e.g. for a CI dispatch): -Pkortty.packaging.externalRuntimeImage=false
val externalRuntimeImage =
    (findProperty("kortty.packaging.externalRuntimeImage") as String?)?.toBoolean() ?: true
val jlinkExecutable = packagingJavaLauncher.map { launcher ->
    launcher.metadata.installationPath
        .file(if (isWindows) "bin/jlink.exe" else "bin/jlink")
        .asFile.absolutePath
}
val runtimeImageDir = layout.buildDirectory.dir("runtime-image")

val prepareRuntimeImage = tasks.register("prepareRuntimeImage") {
    group = "build"
    description = "Builds the jlink runtime image for jpackage and strips dead weight (lib/ct.sym)."
    inputs.property("modules", runtimeModules)
    inputs.property("jlinkOptions", runtimeJlinkOptions)
    inputs.property("jlinkPath", jlinkExecutable)
    outputs.dir(runtimeImageDir)
    doLast {
        val outDir = runtimeImageDir.get().asFile
        // jlink refuses an existing output directory; deleting first also guarantees a
        // half-written image from an aborted run can never be consumed.
        outDir.deleteRecursively()
        val command = mutableListOf(jlinkExecutable.get(), "--add-modules", runtimeModules)
        command.addAll(runtimeJlinkOptions)
        command.addAll(listOf("--output", outDir.absolutePath))
        val process = ProcessBuilder(command).inheritIO().start()
        if (process.waitFor() != 0) {
            throw GradleException("jlink failed for the packaging runtime image")
        }
        // ct.sym is a zip of javac API signatures, not code — deleting it before jpackage
        // copies and signs the bundle is safe. Fail loudly if a future JDK stops shipping it
        // so this deletion (and the whole external-image detour) can be retired.
        val ctSym = outDir.resolve("lib/ct.sym")
        if (!ctSym.isFile) {
            throw GradleException("Expected lib/ct.sym in the jlink image at $ctSym")
        }
        if (!ctSym.delete()) {
            throw GradleException("Could not delete $ctSym")
        }
    }
}

// Gemeinsame jpackage Parameter
fun getJpackageBaseArgs(appName: String, appVersion: String, mainJar: String, inputDir: String, outputDir: String): MutableList<String> {
    val args = mutableListOf(
        jpackageExecutable.get(),
        "--name", appName,
        "--app-version", appVersion,
        "--vendor", "korTTY",
        "--copyright", "Copyright (c) 2026 Daniel Mengel",
        "--description", "SSH Client",
        "--input", inputDir,
        "--main-jar", mainJar,
        "--main-class", "de.kortty.Launcher",
        "--dest", outputDir,
        "--java-options", "-Djava.awt.headless=false",
        "--java-options", "--enable-native-access=ALL-UNNAMED",
        // Conservative memory bounds: the JVM default max heap is 25% of physical RAM (8 GB on
        // a 32 GB machine). 2 GB is generous for terminal buffers/chats/exports; WebView/WebKit
        // memory is native and NOT governed by the heap. The periodic-GC (JEP 346) and free-ratio
        // bounds uncommit idle heap so RSS shrinks back after load. G1 is deliberately NOT selected
        // explicitly here — it is the JDK default, and baking `-XX:+UseG1GC` would collide
        // ("Multiple garbage collectors selected") with the opt-in ZGC profile that the JVM-resource
        // relaunch applies via _JAVA_OPTIONS. The G1-only flags below are inert (not fatal) under ZGC.
        // Beware: an unrecognized -XX flag aborts JVM startup, i.e. the packaged app would not launch.
        "--java-options", "-Xms64m",
        "--java-options", "-Xmx2g",
        "--java-options", "-XX:G1PeriodicGCInterval=60000",
        "--java-options", "-XX:MinHeapFreeRatio=10",
        "--java-options", "-XX:MaxHeapFreeRatio=25",
        // Belt-and-braces for MacGlassQuitHook: the packaged app loads JavaFX from the class path
        // (unnamed module) so this is not strictly required, but it keeps the native-quit hook
        // working if a future packaging change ever puts JavaFX on the module path. With no
        // javafx.graphics MODULE present it degrades to an ignorable "unknown module" warning.
        "--java-options", "--add-exports=javafx.graphics/com.sun.glass.ui=ALL-UNNAMED"
    )
    // One line reaches every image and installer: getJpackageBaseArgs is shared by the macOS
    // app-image, the Windows app-image and msi, and the Linux app-image, deb and rpm. jpackageDmg
    // builds its own argument list and repackages the finished .app via --app-image, so it must NOT
    // receive this — it inherits the launcher with the bundle.
    // The control CLI and the session worker (one isolated SSH session per process).
    for (launcher in listOf(
            "kortty-cli=" + cliLauncherProperties.get().asFile.absolutePath,
            "kortty-session-worker=" + workerLauncherProperties.get().asFile.absolutePath)) {
        args.addAll(listOf("--add-launcher", launcher))
    }
    if (externalRuntimeImage) {
        // The image from prepareRuntimeImage (same modules/options, minus lib/ct.sym).
        args.addAll(listOf("--runtime-image", runtimeImageDir.get().asFile.absolutePath))
    } else {
        args.addAll(listOf(
            "--add-modules", runtimeModules,
            "--jlink-options", runtimeJlinkOptions.joinToString(" ")))
    }
    googleJavaFormatJvmArgs.forEach { javaOption ->
        args.addAll(listOf("--java-options", javaOption))
    }
    return args
}

// ==================== macOS ====================
if (isMac) {
    val macNativeJarPatterns = listOf(
        Regex("""^jna-[\w.\-]+\.jar$"""),
        Regex("""^pty4j-[\w.\-]+\.jar$"""),
        // zstd-jni bundles libzstd-jni-<ver>.dylib; without a Developer-ID signature the
        // notarization of the DMG fails on the jar-internal dylib (same story as pty4j).
        Regex("""^zstd-jni-[\w.\-]+\.jar$"""),
        // jSerialComm bundles libjSerialComm.jnilib, unsigned upstream — same treatment.
        Regex("""^jSerialComm-[\w.\-]+\.jar$""")
        // Do NOT add javafx-*.jar here: this task signs with `--options runtime`, and the resulting
        // hardened-runtime flag on libjfxwebkit.dylib kills JavaScriptCore's JIT (WebView dies the
        // instant JS executes, no crash report). The answer to a JavaFX patch whose dylibs the notary
        // rejects is a different patch, not re-signing — verifyJavaFxUpstreamSignatures picks that
        // fight before a release build ever starts. See javaFxVersion.
    )

    // Icon-Funktion für macOS: Versuche .icns, sonst verwende PNG
    fun getMacIcon(): File {
        val icnsFile = file("src/main/resources/icon/kortty_icon.icns")
        val pngFile = file("src/main/resources/icon/kortty_icon.png")
        
        return when {
            icnsFile.exists() -> icnsFile
            pngFile.exists() -> {
                println("WARNUNG: .icns Icon nicht gefunden, verwende PNG. Für bessere Ergebnisse erstelle ein .icns Icon.")
                pngFile
            }
            else -> throw GradleException("korTTY Icon nicht gefunden! Bitte erstelle src/main/resources/icon/kortty_icon.icns oder kortty_icon.png")
        }
    }

    // Decides the javaFxVersion bump rule (see there) in seconds and without a release build: it
    // reads the signatures off the RESOLVED artifacts, so it needs no signing identity, no
    // notarization and no packaging — only macOS itself, for codesign. Wired into `test` below,
    // which is what CI runs on macos-latest for every PR.
    val verifyJavaFxUpstreamSignatures = tasks.register("verifyJavaFxUpstreamSignatures") {
        group = "verification"
        description = "Asserts the resolved JavaFX macOS dylibs carry Gluon's Developer ID signature (not adhoc), which is what korTTY ships unmodified and what Apple's notary accepts."

        inputs.files(configurations.runtimeClasspath)
        val marker = layout.buildDirectory.file("verification/javafx-upstream-signatures.txt")
        outputs.file(marker)

        doLast {
            val javaFxJarPattern = Regex("""^javafx-[\w.\-]+\.jar$""")
            val jars = configurations.runtimeClasspath.get().files
                .filter { javaFxJarPattern.matches(it.name) }
                .sortedBy { it.name }
            if (jars.isEmpty()) {
                throw GradleException("No JavaFX artifacts on the runtime classpath to verify.")
            }

            val workDir = layout.buildDirectory.get().asFile.resolve("verification/javafx-upstream-signatures")
            delete(workDir)
            val report = StringBuilder("JavaFX $javaFxVersion upstream macOS signatures\n")
            var checked = 0

            jars.forEach { jar ->
                ZipFile(jar).use { archive ->
                    archive.entries().asSequence()
                        .filter { !it.isDirectory && it.name.endsWith(".dylib") }
                        .forEach { entry ->
                            val dylib = workDir.resolve(jar.nameWithoutExtension).resolve(entry.name)
                            dylib.parentFile.mkdirs()
                            archive.getInputStream(entry).use { input ->
                                Files.copy(input, dylib.toPath(), StandardCopyOption.REPLACE_EXISTING)
                            }
                            val signature = assertGluonSignedJavaFxNative(dylib, entry.name, jar.name)
                            val flags = Regex("""\bflags=(\S+)""").find(signature)?.groupValues?.get(1)
                            report.append("${jar.name}: ${entry.name} $flags\n")
                            checked++
                        }
                }
            }

            delete(workDir)
            marker.get().asFile.parentFile.mkdirs()
            marker.get().asFile.writeText(report.toString())
            println("JavaFX $javaFxVersion: $checked macOS dylib(s) carry Gluon's Developer ID signature with a timestamp.")
        }
    }

    // A bad bump must fail here, not at notarization: `test` is what the Test workflow runs on
    // macos-latest for every PR and every push to main.
    tasks.named("test") { dependsOn(verifyJavaFxUpstreamSignatures) }

    tasks.register("signMacBundledNativeLibraries") {
        dependsOn("prepareJpackage")
        onlyIf { macSignEnabled }

        doLast {
            if (macSigningIdentity.isNullOrEmpty()) {
                throw GradleException("macOS signing is enabled but property 'kortty.macos.signingIdentity' is missing.")
            }

            val libsDir = jpackageInput.get().asFile.resolve("libs")
            val jarFiles = libsDir.listFiles()
                ?.filter { file -> macNativeJarPatterns.any { pattern -> pattern.matches(file.name) } }
                .orEmpty()

            if (jarFiles.isEmpty()) {
                throw GradleException("No bundled macOS native JARs found in ${libsDir.absolutePath}.")
            }

            val keychainArgs = if (!macSigningKeychain.isNullOrEmpty()) {
                listOf("--keychain", macSigningKeychain)
            } else {
                emptyList()
            }

            jarFiles.forEach { jarFile ->
                val tempDir = layout.buildDirectory.get().asFile
                    .resolve("mac-native-signing")
                    .resolve(jarFile.nameWithoutExtension)

                delete(tempDir)
                tempDir.mkdirs()

                copy {
                    from(zipTree(jarFile))
                    into(tempDir)
                }

                val nativeFiles = tempDir.walkTopDown()
                    .filter { it.isFile && (it.extension == "dylib" || it.extension == "jnilib") }
                    .toList()

                if (nativeFiles.isEmpty()) {
                    println("No macOS native binaries found in ${jarFile.name}; skipping repack.")
                    delete(tempDir)
                    return@forEach
                }

                nativeFiles.forEach { nativeFile ->
                    val codesignCommand = listOf(
                        "codesign",
                        "--force",
                        "--sign", macSigningIdentity,
                        "--timestamp",
                        "--options", "runtime"
                    ) + keychainArgs + listOf(nativeFile.absolutePath)

                    val codesignProcess = ProcessBuilder(codesignCommand)
                        .directory(project.rootDir)
                        .inheritIO()
                        .start()

                    if (codesignProcess.waitFor() != 0) {
                        throw GradleException("codesign failed for ${nativeFile.absolutePath}")
                    }
                }

                delete(jarFile)
                ant.withGroovyBuilder {
                    "zip"("destfile" to jarFile.absolutePath, "basedir" to tempDir.absolutePath)
                }
                delete(tempDir)
            }
        }
    }
    
    // jpackage Task für macOS .app
    tasks.register<Exec>("jpackage") {
        dependsOn("signMacBundledNativeLibraries")
        dependsOn(prepareRuntimeImage)
        dependsOn(prepareCliLauncherProperties)

        val appName = "korTTY"
        val appVersion = project.version.toString().replace("-SNAPSHOT", "")
        val mainJar = tasks.jar.get().archiveFileName.get()
        val inputDir = jpackageInput.get().asFile.absolutePath + "/libs"
        val outputDir = jpackageDir.get().asFile.absolutePath
        val appBundle = jpackageDir.get().asFile.resolve("$appName.app")
        val iconFile = getMacIcon()
        
        doFirst {
            file(outputDir).mkdirs()
            if (appBundle.exists()) {
                delete(appBundle)
            }
        }
        
        val args = getJpackageBaseArgs(appName, appVersion, mainJar, inputDir, outputDir)
        args.addAll(listOf(
            "--type", "app-image",
            "--mac-package-name", appName,
            "--icon", iconFile.absolutePath
        ))
        if (macSignEnabled) {
            if (macSigningIdentity.isNullOrEmpty()) {
                throw GradleException("macOS signing is enabled but property 'kortty.macos.signingIdentity' is missing.")
            }
            args.addAll(listOf(
                "--mac-sign",
                "--mac-signing-key-user-name", macSigningIdentity
            ))
            if (!macSigningKeychain.isNullOrEmpty()) {
                args.addAll(listOf("--mac-signing-keychain", macSigningKeychain))
            }
        }
        
        commandLine(args)
    }
    
    // jpackage Task für macOS .dmg Installer
    // Packages the app image the `jpackage` task already produced, rather than building a second
    // one from --input. That second image used to be signed independently and was submitted to the
    // notary sight-unseen: the app that gets notarized, stapled and JIT-smoked is the standalone
    // korTTY.app, so a bad signature in the DMG's own copy only surfaced as a rejected submission
    // at the very end of a release build (issue #245). One image now, verified before it is sent.
    //
    // Deliberately NOT dependsOn("jpackage"): the release workflow runs the two in separate Gradle
    // invocations with notarization and stapling in between, and `jpackage` has no up-to-date check,
    // so a task dependency would rebuild and re-sign the app image and throw the stapled ticket away.
    tasks.register<Exec>("jpackageDmg") {
        val appName = "korTTY"
        val appVersion = project.version.toString().replace("-SNAPSHOT", "")
        val outputDir = jpackageDir.get().asFile.absolutePath
        val appImage = jpackageDir.get().asFile.resolve("$appName.app")
        val dmgFile = jpackageDir.get().asFile.resolve("$appName-$appVersion.dmg")
        val iconFile = getMacIcon()

        doFirst {
            if (!appImage.isDirectory) {
                throw GradleException(
                    "No app image at ${appImage.absolutePath}. jpackageDmg packages the image the " +
                        "jpackage task builds (and that CI notarizes and staples in between), so run " +
                        "`./gradlew jpackage` first — with the same signing properties.")
            }
            file(outputDir).mkdirs()
            if (dmgFile.exists()) {
                delete(dmgFile)
            }
        }

        val args = mutableListOf(
            jpackageExecutable.get(),
            "--type", "dmg",
            "--app-image", appImage.absolutePath,
            "--name", appName,
            "--app-version", appVersion,
            "--vendor", "korTTY",
            "--copyright", "Copyright (c) 2026 Daniel Mengel",
            "--license-file", layout.projectDirectory.file("LICENSE").asFile.absolutePath,
            "--description", "SSH Client",
            "--dest", outputDir,
            "--mac-package-name", appName,
            "--icon", iconFile.absolutePath
        )
        // --mac-sign stays: jpackage re-signs the app image it copies into the DMG no matter what,
        // because it swaps Contents/app/.jpackage.xml for a .package marker and that breaks the
        // seal. Without an identity it would fall back to an ad-hoc signature, which the notary
        // rejects outright. The point of --app-image is that the PAYLOAD is now the image that was
        // built and verified once; verifyDmgAppImage proves that and checks the fresh signature
        // before the DMG is ever submitted.
        if (macSignEnabled) {
            if (macSigningIdentity.isNullOrEmpty()) {
                throw GradleException("macOS signing is enabled but property 'kortty.macos.signingIdentity' is missing.")
            }
            args.addAll(listOf(
                "--mac-sign",
                "--mac-signing-key-user-name", macSigningIdentity
            ))
            if (!macSigningKeychain.isNullOrEmpty()) {
                args.addAll(listOf("--mac-signing-keychain", macSigningKeychain))
            }
        }

        commandLine(args)

        // jpackage always writes zlib-compressed (UDZO) DMGs; converting to LZMA (ULMO,
        // mountable on macOS 10.15+) shrinks the download ~15-25%. This runs before the CI
        // notarization/stapling steps that follow this task, and the conversion preserves the
        // signed .app inside bit-for-bit — only the container compression changes.
        doLast {
            val lzmaFile = File(dmgFile.parentFile, "${dmgFile.nameWithoutExtension}-ulmo.dmg")
            delete(lzmaFile)
            val process = ProcessBuilder(
                "hdiutil", "convert", dmgFile.absolutePath,
                "-format", "ULMO",
                "-o", lzmaFile.absolutePath
            ).redirectErrorStream(true).start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            if (process.waitFor() != 0) {
                throw GradleException("hdiutil convert to ULMO failed:\n$output")
            }
            delete(dmgFile)
            if (!lzmaFile.renameTo(dmgFile)) {
                throw GradleException("Could not replace ${dmgFile.name} with the LZMA-converted DMG")
            }
            println("DMG converted to ULMO (LZMA): ${dmgFile.length() / (1024 * 1024)} MB")

            // The container's own signature has to be applied after the conversion, which rewrites
            // the file: jpackage signed the pre-conversion DMG, and that signature does not survive.
            if (macSignEnabled) {
                val codesignCommand = listOf(
                    "codesign", "--force", "--sign", macSigningIdentity!!, "--timestamp"
                ) + (if (!macSigningKeychain.isNullOrEmpty()) listOf("--keychain", macSigningKeychain) else emptyList()) +
                    listOf(dmgFile.absolutePath)
                val signDiagnostics = mutableListOf<String>()
                var signed = false
                for (attempt in 1..2) {
                    val signLog = layout.buildDirectory.get().asFile
                        .resolve("verification/dmg-codesign-attempt-$attempt.log")
                    println("Signing the converted DMG (attempt $attempt of 2).")
                    val exitCode = runBoundedProcess(codesignCommand, 90, signLog)
                    val output = processLog(signLog)
                    if (exitCode == 0) {
                        signed = true
                        println("DMG container signature applied.")
                        break
                    }
                    signDiagnostics += buildString {
                        append("Attempt $attempt ")
                        append(if (exitCode == null) "timed out after 90 seconds" else "exited with $exitCode")
                        if (output.isNotEmpty()) append(":\n$output")
                    }
                    if (attempt == 1) {
                        Thread.sleep(2_000)
                    }
                }
                if (!signed) {
                    throw GradleException(
                        "codesign failed for ${dmgFile.absolutePath} after two bounded attempts:\n" +
                            signDiagnostics.joinToString("\n\n")
                    )
                }
            }

            verifyDmgAppImage(dmgFile, appImage)
        }
    }

    // Standalone form of the check jpackageDmg runs at the end of its own build, for a DMG that
    // already exists — e.g. re-checking a downloaded release artifact against the local app image.
    tasks.register("verifyMacDmgAppImage") {
        group = "verification"
        description = "Verifies the app inside build/jpackage's DMG and proves it is the same image as build/jpackage/korTTY.app."

        doLast {
            val appImage = jpackageDir.get().asFile.resolve("korTTY.app")
            val dmgFile = jpackageDir.get().asFile.listFiles()
                ?.firstOrNull { it.isFile && it.name.startsWith("korTTY-") && it.extension == "dmg" }
                ?: throw GradleException("No korTTY-*.dmg in ${jpackageDir.get().asFile.absolutePath}.")
            if (!appImage.isDirectory) {
                throw GradleException("No app image at ${appImage.absolutePath} to compare against.")
            }
            verifyDmgAppImage(dmgFile, appImage)
        }
    }

    // verifyJpackageStaging carries the JavaFX-signature assertion, so on macOS it has to see the
    // staging directory as jpackage will: after the native re-signing step, before packaging.
    verifyJpackageStaging.configure { mustRunAfter("signMacBundledNativeLibraries") }
    tasks.named("jpackage") { dependsOn(verifyJpackageStaging, "verifyJavaFxUpstreamSignatures") }
    tasks.named("jpackageDmg") { dependsOn(verifyJpackageStaging, "verifyJavaFxUpstreamSignatures") }

    // The other WebView smokes run on the Gradle test classpath, i.e. against unsigned JavaFX jars,
    // so they structurally cannot see the signing trap at javaFxVersion — a hardened re-sign only
    // kills JavaScriptCore's JIT once the dylib is actually signed that way. This runs the shipped
    // launcher of the packaged (and in CI notarized/stapled) bundle instead, which is the only
    // process that proves JavaScript still executes in what users will download.
    tasks.register("packagedMacWebViewJitSmoke") {
        group = "verification"
        description = "Executes JIT-hot JavaScript in a WebView inside the packaged korTTY.app."

        doLast {
            val launcher = jpackageDir.get().asFile.resolve("korTTY.app/Contents/MacOS/korTTY")
            if (!launcher.isFile || !launcher.canExecute()) {
                throw GradleException(
                    "Packaged macOS launcher not found or not executable: ${launcher.absolutePath}. " +
                        "Run the jpackage task first.")
            }

            // JavaFX unpacks its in-jar dylibs into $user.home/.openjfx/cache/<version>, keyed by
            // version only — a cache left behind by an earlier run would hide the bundle's own
            // (possibly re-signed) libjfxwebkit.dylib. A throwaway home forces a fresh unpack and
            // keeps the smoke out of the real ~/.kortty. The launcher bakes its JVM options into the
            // signed bundle, so user.home has to arrive via _JAVA_OPTIONS.
            val smokeHome = layout.buildDirectory.get().asFile.resolve("verification/webview-jit-smoke-home")
            delete(smokeHome)
            smokeHome.mkdirs()

            // The launcher's own output has to reach the build log: a SIGKILLed WebView leaves no
            // crash report, so this transcript is the only diagnosis a release engineer gets.
            // inheritIO() would route it to the Gradle daemon's console instead of the CI log.
            val smokeLog = layout.buildDirectory.get().asFile.resolve("verification/webview-jit-smoke.log")
            smokeLog.parentFile.mkdirs()

            val process = ProcessBuilder(launcher.absolutePath, "--webview-jit-smoke")
                .directory(project.rootDir)
                .redirectErrorStream(true)
                .redirectOutput(smokeLog)
                .apply {
                    environment()["HOME"] = smokeHome.absolutePath
                    environment()["_JAVA_OPTIONS"] = "-Duser.home=${smokeHome.absolutePath}"
                }
                .start()

            val finished = process.waitFor(10, TimeUnit.MINUTES)
            if (!finished) {
                process.destroyForcibly()
            }
            val transcript = smokeLog.takeIf { it.isFile }?.readText().orEmpty().trim()
            if (transcript.isNotEmpty()) {
                println(transcript)
            }

            if (!finished) {
                throw GradleException(
                    "The packaged WebView JavaScript smoke timed out after 10 minutes: " +
                        "${launcher.absolutePath} never returned a result.")
            }

            val exitCode = process.exitValue()
            if (exitCode != 0) {
                val signalHint = if (exitCode > 128) {
                    " The launcher died from signal ${exitCode - 128} — that is the macOS signing " +
                        "trap: a bundled JavaFX dylib carries a hardened-runtime re-signature, which " +
                        "kills JavaScriptCore's JIT the instant JS executes (SIGKILL, no crash " +
                        "report). Check macNativeJarPatterns and javaFxVersion."
                } else {
                    ""
                }
                throw GradleException(
                    "The packaged WebView JavaScript smoke failed with exit code $exitCode.$signalHint")
            }

            delete(smokeHome)
        }
    }
}

// ==================== Windows ====================
if (isWindows) {
    // Windows icons must be .ico for jpackage; fall back to default icon if missing.
    fun getWindowsIcon(): File? {
        val icoFile = file("src/main/resources/icon/kortty_icon.ico")
        return if (icoFile.exists()) {
            icoFile
        } else {
            println("WARN: .ico icon not found. Using default Windows icon.")
            null
        }
    }
    
    // jpackage Task für Windows .exe
    tasks.register<Exec>("jpackage") {
        dependsOn("prepareJpackage")
        dependsOn(prepareRuntimeImage)
        dependsOn(prepareCliLauncherProperties)

        val appName = "korTTY"
        val appVersion = project.version.toString().replace("-SNAPSHOT", "")
        val mainJar = tasks.jar.get().archiveFileName.get()
        val inputDir = jpackageInput.get().asFile.absolutePath + "/libs"
        val outputDir = jpackageDir.get().asFile.absolutePath
        val iconFile = getWindowsIcon()
        
        doFirst {
            file(outputDir).mkdirs()
        }
        
        val args = getJpackageBaseArgs(appName, appVersion, mainJar, inputDir, outputDir)
        args.addAll(listOf("--type", "app-image"))
        if (iconFile != null) {
            args.addAll(listOf("--icon", iconFile.absolutePath))
        }
        
        commandLine(args)
    }
    
    // jpackage Task für Windows .msi Installer
    tasks.register<Exec>("jpackageMsi") {
        dependsOn("prepareJpackage")
        dependsOn(prepareRuntimeImage)
        dependsOn(prepareCliLauncherProperties)

        val appName = "korTTY"
        val appVersion = project.version.toString().replace("-SNAPSHOT", "")
        val mainJar = tasks.jar.get().archiveFileName.get()
        val inputDir = jpackageInput.get().asFile.absolutePath + "/libs"
        val outputDir = jpackageDir.get().asFile.absolutePath
        val iconFile = getWindowsIcon()
        
        doFirst {
            file(outputDir).mkdirs()
        }
        
        val args = getJpackageBaseArgs(appName, appVersion, mainJar, inputDir, outputDir)
        args.addAll(listOf(
            "--type", "msi",
            "--license-file", layout.projectDirectory.file("LICENSE").asFile.absolutePath,
            "--win-dir-chooser",
            "--win-menu",
            "--win-shortcut"
        ))
        if (iconFile != null) {
            args.addAll(listOf("--icon", iconFile.absolutePath))
        }
        
        commandLine(args)
    }
}

// ==================== Linux ====================
if (isLinux) {
    // Icon-Funktion für Linux: Verwende PNG Icon
    fun getLinuxIcon(): File {
        val pngFile = file("src/main/resources/icon/kortty_icon.png")
        
        if (!pngFile.exists()) {
            throw GradleException("korTTY Icon nicht gefunden! Bitte erstelle src/main/resources/icon/kortty_icon.png")
        }
        
        return pngFile
    }
    
    // jpackage Task für Linux App-Image
    tasks.register<Exec>("jpackage") {
        dependsOn("prepareJpackage")
        dependsOn(prepareRuntimeImage)
        dependsOn(prepareCliLauncherProperties)

        val appName = "korTTY"
        val appVersion = project.version.toString().replace("-SNAPSHOT", "")
        val mainJar = tasks.jar.get().archiveFileName.get()
        val inputDir = jpackageInput.get().asFile.absolutePath + "/libs"
        val outputDir = jpackageDir.get().asFile.absolutePath
        val iconFile = getLinuxIcon()
        
        doFirst {
            file(outputDir).mkdirs()
        }
        
        val args = getJpackageBaseArgs(appName, appVersion, mainJar, inputDir, outputDir)
        args.addAll(listOf(
            "--type", "app-image",
            "--icon", iconFile.absolutePath
        ))
        
        commandLine(args)
    }
    
    // jpackage Task für Linux .deb Package
    tasks.register<Exec>("jpackageDeb") {
        dependsOn("prepareJpackage")
        dependsOn(prepareRuntimeImage)
        dependsOn(prepareCliLauncherProperties)

        val appName = "korTTY"
        val appVersion = project.version.toString().replace("-SNAPSHOT", "")
        val mainJar = tasks.jar.get().archiveFileName.get()
        val inputDir = jpackageInput.get().asFile.absolutePath + "/libs"
        val outputDir = jpackageDir.get().asFile.absolutePath
        val iconFile = getLinuxIcon()
        
        doFirst {
            file(outputDir).mkdirs()
        }
        
        val args = getJpackageBaseArgs(appName, appVersion, mainJar, inputDir, outputDir)
        args.addAll(listOf(
            "--type", "deb",
            "--license-file", layout.projectDirectory.file("LICENSE").asFile.absolutePath,
            "--linux-package-name", appName.lowercase(),
            "--linux-shortcut",
            "--icon", iconFile.absolutePath
        ))
        
        commandLine(args)
    }
    
    // jpackage Task für Linux .rpm Package
    tasks.register<Exec>("jpackageRpm") {
        dependsOn("prepareJpackage")
        dependsOn(prepareRuntimeImage)
        dependsOn(prepareCliLauncherProperties)

        val appName = "korTTY"
        val appVersion = project.version.toString().replace("-SNAPSHOT", "")
        val mainJar = tasks.jar.get().archiveFileName.get()
        val inputDir = jpackageInput.get().asFile.absolutePath + "/libs"
        val outputDir = jpackageDir.get().asFile.absolutePath
        val iconFile = getLinuxIcon()
        
        doFirst {
            file(outputDir).mkdirs()
        }
        
        val args = getJpackageBaseArgs(appName, appVersion, mainJar, inputDir, outputDir)
        args.addAll(listOf(
            "--type", "rpm",
            "--license-file", layout.projectDirectory.file("LICENSE").asFile.absolutePath,
            "--linux-package-name", appName.lowercase(),
            "--linux-rpm-license-type", "MIT",
            "--linux-shortcut",
            "--icon", iconFile.absolutePath
        ))
        
        commandLine(args)
    }
}

tasks.named<JavaExec>("run") {
    val jmxEnable = project.findProperty("jmx") == "true"
    // JVM-Argumente zur Unterdrückung von JavaFX-Warnungen
    jvmArgs(listOf(
        // Öffne Zugriff auf interne JavaFX-Module (reduziert Warnungen über restricted methods)
        "--add-opens=javafx.graphics/com.sun.glass.utils=ALL-UNNAMED",
        // MacGlassQuitHook subclasses Glass's internal Application.EventHandler to catch the
        // native macOS quit; com.sun.glass.ui is a qualified export (dev run module-paths JavaFX).
        "--add-exports=javafx.graphics/com.sun.glass.ui=ALL-UNNAMED",
        "--add-opens=javafx.graphics/com.sun.javafx.tk.quantum=ALL-UNNAMED",
        "--add-opens=javafx.graphics/com.sun.marlin=ALL-UNNAMED",
        "--add-opens=java.base/java.lang=ALL-UNNAMED",
        "--add-opens=java.base/java.security=ALL-UNNAMED",
        "--add-opens=java.base/sun.nio.ch=ALL-UNNAMED",
        "--add-opens=java.base/java.io=ALL-UNNAMED",
        "--add-opens=java.base/java.nio=ALL-UNNAMED",
        // Aktiviere native Zugriffe für JavaFX (verhindert Warnungen über System::load)
        "--enable-native-access=javafx.graphics,javafx.media,javafx.web,ALL-UNNAMED",
        // Unterdrücke Warnungen über sun.misc.Unsafe::allocateMemory (von JavaFX intern verwendet)
        // Diese Warnungen kommen von JavaFX's Marlin Renderer und sind harmlos
        "--sun-misc-unsafe-memory-access=allow",
        "-Djava.awt.headless=false"
    ) + if (jmxEnable) listOf(
        // JMX remote monitoring (enable with: ./gradlew run -Pjmx=true)
        "-Dcom.sun.management.jmxremote",
        "-Dcom.sun.management.jmxremote.port=9010",
        "-Dcom.sun.management.jmxremote.local.only=false",
        "-Dcom.sun.management.jmxremote.authenticate=false"
    ) else emptyList())
    // Forward TEST_MODE_KORTTY to the forked app JVM (daemon-safe) so `TEST_MODE_KORTTY=1 ./gradlew run`
    // starts korTTY without the master-password gate.
    environment("TEST_MODE_KORTTY", providers.environmentVariable("TEST_MODE_KORTTY").getOrElse(""))
}

// ==================== Isolated llama.cpp runtime packages ====================

val llamaRuntimePlatform = when {
    isMac -> "macos"
    isWindows -> "windows"
    isLinux -> "linux"
    else -> throw GradleException("Unsupported llama.cpp runtime platform: $osName")
}
val llamaRuntimeArchitecture = when (System.getProperty("os.arch", "").lowercase()) {
    "aarch64", "arm64" -> "aarch64"
    "amd64", "x86_64", "x64" -> "x86_64"
    else -> throw GradleException("Unsupported llama.cpp runtime architecture: ${System.getProperty("os.arch")}")
}
val requestedLlamaBackend = providers.gradleProperty("llama.backend")
    .orElse(if (isMac) "METAL" else "CPU")
    .map { it.uppercase() }
val llamaBuildJobs = providers.gradleProperty("llama.jobs")
    .map { value -> value.toIntOrNull()?.coerceIn(1, 32)
        ?: throw GradleException("-Pllama.jobs must be an integer between 1 and 32.") }
    .orElse(Runtime.getRuntime().availableProcessors().coerceIn(1, 8))
val llamaSourceArchive = layout.buildDirectory.file("llama-runtime/downloads/llama.cpp-$llamaCppCommit.tar.gz")
val llamaSourceArchiveRoot = layout.buildDirectory.dir("llama-runtime/source-archive")
val llamaSourceDirectory = llamaSourceArchiveRoot.map { it.dir("llama.cpp-$llamaCppCommit") }
val llamaNativeBuildDirectory = layout.buildDirectory.dir(
    requestedLlamaBackend.map { "llama-runtime/native-$llamaRuntimePlatform-$llamaRuntimeArchitecture-${it.lowercase()}" })
val llamaRuntimeStageDirectory = layout.buildDirectory.dir(
    requestedLlamaBackend.map { "llama-runtime/stage-$llamaRuntimePlatform-$llamaRuntimeArchitecture-${it.lowercase()}" })
val llamaRuntimePackageDirectory = layout.buildDirectory.dir("llama-runtime/packages")

tasks.register("verifyLlamaCppPin") {
    group = "verification"
    description = "Validates the immutable llama.cpp tag/commit/source SHA pin."
    doLast {
        check(llamaCppTag.matches(Regex("b[0-9]+"))) { "llama.cpp tag must use the bNNNN release form." }
        check(llamaCppCommit.matches(Regex("[0-9a-f]{40}"))) { "llama.cpp commit must be a full SHA-1." }
        check(llamaCppSourceSha256.matches(Regex("[0-9a-f]{64}"))) { "llama.cpp source SHA-256 is invalid." }

        // Bind tag -> commit -> digest. downloadLlamaCppSource fetches by COMMIT and verifies the
        // SHA-256, so commit -> bytes is already bound cryptographically; what nothing else checks
        // is that the TAG names that commit. A wrong tag builds fine and mislabels the result,
        // because the tag feeds llamaRuntimeId, LLAMA_BUILD_NUMBER and the release manifest.
        val pinnedRow = llamaCppKnownPins[llamaCppTag]
            ?: throw GradleException(
                "llama.cpp tag $llamaCppTag has no pin.$llamaCppTag row in $llamaCppPinPath. " +
                    "A pin bump must add one recording that tag's upstream commit and source archive " +
                    "SHA-256; an unrecorded tag cannot be verified and is rejected instead of skipped.")
        check(pinnedRow.first == llamaCppCommit) {
            "llama.cpp $llamaCppTag is recorded at commit ${pinnedRow.first}, but the pin declares $llamaCppCommit."
        }
        check(pinnedRow.second == llamaCppSourceSha256) {
            "llama.cpp $llamaCppTag is recorded with source SHA-256 ${pinnedRow.second}, " +
                "but the pin declares $llamaCppSourceSha256."
        }
        // Validate every row, not just the active one, so a malformed entry fails on the commit that
        // introduces it rather than months later when it becomes the active pin.
        llamaCppKnownPins.forEach { (tag, row) ->
            check(tag.matches(Regex("b[0-9]+"))) { "$llamaCppPinPath: \"pin.$tag\" must use the bNNNN release form." }
            check(row.first.matches(Regex("[0-9a-f]{40}"))) { "$llamaCppPinPath: pin.$tag commit must be a full SHA-1." }
            check(row.second.matches(Regex("[0-9a-f]{64}"))) { "$llamaCppPinPath: pin.$tag SHA-256 must be 64 hex chars." }
        }
        check(llamaRuntimeRevision.matches(Regex("kortty[1-9][0-9]*"))) { "Runtime revision must be immutable (korttyN)." }
        check(requestedLlamaBackend.get() in setOf("CPU", "METAL", "VULKAN")) {
            "-Pllama.backend must be CPU, METAL, or VULKAN."
        }
        check(requestedLlamaBackend.get() != "METAL" || isMac) { "The Metal backend is available only on macOS." }
    }
}

tasks.register("downloadLlamaCppSource") {
    group = "llama runtime"
    description = "Downloads and SHA-256 verifies the pinned llama.cpp source archive."
    dependsOn("verifyLlamaCppPin")
    outputs.file(llamaSourceArchive)
    doLast {
        val destination = llamaSourceArchive.get().asFile.toPath()
        Files.createDirectories(destination.parent)

        fun sha256(path: java.nio.file.Path): String {
            val digest = MessageDigest.getInstance("SHA-256")
            Files.newInputStream(path).use { input ->
                val buffer = ByteArray(128 * 1024)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    digest.update(buffer, 0, count)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }

        if (Files.isRegularFile(destination) && sha256(destination) == llamaCppSourceSha256) {
            logger.lifecycle("Using verified cached llama.cpp source archive: $destination")
            return@doLast
        }
        Files.deleteIfExists(destination)
        val partial = destination.resolveSibling(destination.fileName.toString() + ".part")
        Files.deleteIfExists(partial)
        val sourceUri = URI("https://github.com/ggml-org/llama.cpp/archive/$llamaCppCommit.tar.gz")
        val connection = sourceUri.toURL().openConnection().apply {
            connectTimeout = 15_000
            readTimeout = 120_000
            setRequestProperty("User-Agent", "korTTY-llama-runtime-builder/$version")
        }
        try {
            connection.getInputStream().use { input -> Files.copy(input, partial) }
            val actual = sha256(partial)
            if (actual != llamaCppSourceSha256) {
                throw GradleException("llama.cpp source SHA-256 mismatch: expected $llamaCppSourceSha256, got $actual")
            }
            Files.move(partial, destination, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } finally {
            Files.deleteIfExists(partial)
        }
    }
}

tasks.register<Sync>("extractLlamaCppSource") {
    group = "llama runtime"
    description = "Extracts the verified llama.cpp source archive."
    dependsOn("downloadLlamaCppSource")
    from(llamaSourceArchive.map { tarTree(resources.gzip(it.asFile)) })
    into(llamaSourceArchiveRoot)
    doFirst { delete(llamaSourceArchiveRoot) }
}

tasks.register<Exec>("configureLlamaRuntime") {
    group = "llama runtime"
    description = "Configures a hardened standalone llama-server build."
    dependsOn("extractLlamaCppSource")
    inputs.dir(llamaSourceDirectory)
    outputs.dir(llamaNativeBuildDirectory)
    doFirst {
        val backend = requestedLlamaBackend.get()
        val arguments = mutableListOf(
            "cmake",
            "-S", llamaSourceDirectory.get().asFile.absolutePath,
            "-B", llamaNativeBuildDirectory.get().asFile.absolutePath,
            "-DCMAKE_BUILD_TYPE=Release",
            "-DLLAMA_BUILD_NUMBER=${llamaCppTag.removePrefix("b")}",
            "-DLLAMA_BUILD_COMMIT=$llamaCppCommit",
            "-DBUILD_SHARED_LIBS=OFF",
            "-DLLAMA_BUILD_SERVER=ON",
            "-DLLAMA_BUILD_TESTS=OFF",
            "-DLLAMA_BUILD_EXAMPLES=OFF",
            "-DLLAMA_BUILD_TOOLS=ON",
            "-DLLAMA_BUILD_APP=OFF",
            "-DLLAMA_CURL=OFF",
            // korTTY downloads models itself and serves the API on loopback only, so llama-server
            // needs no HTTPS. Upstream defaults this ON and links whatever OpenSSL the build host
            // has as a shared library, which the package does not ship: on Windows the runner's
            // libssl-3-x64.dll made every package fail its health check with STATUS_DLL_NOT_FOUND
            // on user machines.
            "-DLLAMA_OPENSSL=OFF",
            "-DLLAMA_BUILD_UI=OFF",
            "-DLLAMA_BUILD_WEBUI=OFF",
            "-DLLAMA_USE_PREBUILT_UI=OFF",
            "-DGGML_RPC=OFF",
            "-DGGML_NATIVE=OFF",
            "-DGGML_METAL=${if (backend == "METAL") "ON" else "OFF"}",
            "-DGGML_VULKAN=${if (backend == "VULKAN") "ON" else "OFF"}"
        )
        if (isWindows) {
            arguments += "-DCMAKE_MSVC_RUNTIME_LIBRARY=MultiThreaded"
            // Hosted Windows cannot execute the source-built UI embed helper;
            // use the signed upstream prebuilt UI asset instead.
            arguments += "-DLLAMA_USE_PREBUILT_UI=ON"
        }
        if (isMac) {
            arguments += "-DCMAKE_OSX_ARCHITECTURES=${if (llamaRuntimeArchitecture == "aarch64") "arm64" else "x86_64"}"
            arguments += "-DGGML_ACCELERATE=ON"
        }
        if (backend == "VULKAN" && isLinux) {
            // Debian's SPIR-V headers package installs its config in an
            // architecture-specific CMake directory which is not searched by
            // all runner images.
            arguments += "-DCMAKE_PREFIX_PATH=/usr/share/cmake/SPIRV-Headers;/usr/lib/${if (llamaRuntimeArchitecture == "aarch64") "aarch64-linux-gnu" else "x86_64-linux-gnu"}/cmake/SPIRV-Headers"
        }
        if (backend == "VULKAN" && isWindows) {
            val sdk = System.getenv("VULKAN_SDK")?.takeIf { it.isNotBlank() }
            if (sdk != null) {
                arguments += "-DVulkan_INCLUDE_DIR=$sdk/Include"
                arguments += "-DVulkan_LIBRARY=$sdk/Lib/vulkan-1.lib"
                arguments += "-DVulkan_GLSLC_EXECUTABLE=$sdk/Bin/glslc.exe"
            }
        }
        commandLine(arguments)
    }
}

tasks.register<Exec>("buildLlamaRuntime") {
    group = "llama runtime"
    description = "Builds the pinned static llama-server target."
    dependsOn("configureLlamaRuntime")
    inputs.dir(llamaNativeBuildDirectory)
    doFirst {
        commandLine(
            "cmake", "--build", llamaNativeBuildDirectory.get().asFile.absolutePath,
            "--config", "Release", "--target", "llama-server", "--parallel", llamaBuildJobs.get().toString())
    }
}

tasks.register<Sync>("installLlamaRuntimeStaging") {
    group = "llama runtime"
    description = "Stages llama-server separately from korTTY's application packaging inputs."
    dependsOn("buildLlamaRuntime")
    into(llamaRuntimeStageDirectory)
    from(llamaNativeBuildDirectory) {
        include("**/llama-server", "**/llama-server.exe")
        includeEmptyDirs = false
        eachFile {
            relativePath = org.gradle.api.file.RelativePath(true, "bin", name)
        }
    }
}

val packageLlamaRuntime = tasks.register<Zip>("packageLlamaRuntime") {
    group = "llama runtime"
    description = "Creates an immutable, independently downloadable llama.cpp runtime package."
    dependsOn("installLlamaRuntimeStaging")
    isReproducibleFileOrder = true
    isPreserveFileTimestamps = false
    destinationDirectory.set(llamaRuntimePackageDirectory)
    archiveFileName.set(requestedLlamaBackend.map {
        "$llamaRuntimeId-$llamaRuntimePlatform-$llamaRuntimeArchitecture-${it.lowercase()}.zip"
    })
    from(llamaRuntimeStageDirectory) {
        exclude("include/**", "lib/cmake/**", "share/**")
    }
    from(llamaSourceDirectory.map { it.file("LICENSE") }) {
        into("licenses")
        rename { "llama.cpp-LICENSE" }
    }
}

tasks.register("generateLlamaRuntimeManifest") {
    group = "llama runtime"
    description = "Writes the signed-index package descriptor input for the built runtime."
    dependsOn(packageLlamaRuntime)
    val manifestFile = requestedLlamaBackend.map {
        llamaRuntimePackageDirectory.get().file(
            "$llamaRuntimeId-$llamaRuntimePlatform-$llamaRuntimeArchitecture-${it.lowercase()}.json").asFile
    }
    outputs.file(manifestFile)
    doLast {
        val archive = packageLlamaRuntime.get().archiveFile.get().asFile.toPath()
        val digest = MessageDigest.getInstance("SHA-256")
        Files.newInputStream(archive).use { input ->
            val buffer = ByteArray(128 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        val sha256 = digest.digest().joinToString("") { "%02x".format(it) }
        val backend = requestedLlamaBackend.get().lowercase()
        val entrypoint = if (isWindows) "bin/llama-server.exe" else "bin/llama-server"
        val json = """{
  "runtimeId": "$llamaRuntimeId",
  "llamaTag": "$llamaCppTag",
  "commit": "$llamaCppCommit",
  "apiContractVersion": $llamaRuntimeApiContractVersion,
  "minimumKorttyVersion": "$version",
  "platform": "$llamaRuntimePlatform",
  "architecture": "$llamaRuntimeArchitecture",
  "backend": "$backend",
  "size": ${Files.size(archive)},
  "sha256": "$sha256",
  "downloadUrl": "__PUBLISH_URL__/${archive.fileName}",
  "entrypoint": "$entrypoint",
  "revoked": false
}
"""
        val output = manifestFile.get().toPath()
        Files.createDirectories(output.parent)
        Files.writeString(output, json)
        logger.lifecycle("Runtime package: $archive")
        logger.lifecycle("Runtime descriptor: $output")
    }
}

val connectionGui = sourceSets.create("connectionGui") {
    compileClasspath += sourceSets.main.get().output + configurations.compileClasspath.get()
    runtimeClasspath += sourceSets.main.get().runtimeClasspath
}

dependencies {
    add(connectionGui.implementationConfigurationName, "org.testfx:testfx-core:4.0.18")
    constraints {
        add(connectionGui.runtimeOnlyConfigurationName, "org.assertj:assertj-core:3.27.7") {
            because("TestFX requests AssertJ 3.13.2, affected by CVE-2026-24400")
        }
    }
    add(connectionGui.implementationConfigurationName, "org.hamcrest:hamcrest:3.0")
    add(connectionGui.implementationConfigurationName, platform("org.junit:junit-bom:5.13.4"))
    add(connectionGui.implementationConfigurationName, "org.junit.jupiter:junit-jupiter")
    add(connectionGui.runtimeOnlyConfigurationName, "org.junit.platform:junit-platform-launcher")
}

fun Test.configureConnectionGui() {
    group = "verification"
    testClassesDirs = connectionGui.output.classesDirs
    classpath = connectionGui.runtimeClasspath
    useJUnitPlatform()
    outputs.upToDateWhen { false }
    outputs.doNotCacheIf("Live SSH session") { true }
    systemProperty("prism.order", "sw")
    testLogging.exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
}

tasks.register<Test>("moshGuiTest") {
    configureConnectionGui()
    include("**/MoshGuiTest.class")
    dependsOn("copyMosh4jBundled")
    environment("KORTTY_MOSH4J_RELEASE_DIR", bundledMosh4jDir.get().asFile.absolutePath)
}

tasks.register<Test>("sshGuiTest") {
    configureConnectionGui()
    include("**/SshPasswordGuiTest.class", "**/SshKeyGuiTest.class")
    // JavaFX Application.launch is permitted once per JVM.
    forkEvery = 1
}

tasks.register<Test>("sftpGuiTest") {
    configureConnectionGui()
    include("**/SftpPasswordGuiTest.class", "**/SftpKeyGuiTest.class")
    // JavaFX Application.launch is permitted once per JVM.
    forkEvery = 1
}

tasks.test {
    testLogging.exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    dependsOn("copyMosh4jBundled")
    if (isWindows) {
        dependsOn("copyMonacoBuildNode")
        systemProperty("kortty.test.node", monacoNodeExecutable().absolutePath)
    }
    useTestNG()
    jvmArgs("--enable-native-access=ALL-UNNAMED")
    systemProperty("kortty.mosh4j.testDir", bundledMosh4jDir.get().asFile.absolutePath)
    // Unit tests feed stub answers through the AI parsers; none of them may land in the user's log directory.
    systemProperty("kortty.ai.answerArchive", "off")
}

val packageSizeReportTest = tasks.register<Exec>("packageSizeReportTest") {
    group = "verification"
    description = "Runs the package-size report's PlantUML artifact regression tests."
    inputs.files("scripts/package-size-report.py", "scripts/test_package_size_report.py")
    workingDir(projectDir)
    if (isWindows) {
        commandLine("py", "-3", "scripts/test_package_size_report.py")
    } else {
        commandLine("python3", "scripts/test_package_size_report.py")
    }
}

val guideSegmentExtractorTest = tasks.register<Exec>("guideSegmentExtractorTest") {
    group = "verification"
    description = "Runs the guide translation-manifest extractor's regression tests."
    inputs.files("scripts/extract_guide_segments.py", "scripts/test_extract_guide_segments.py")
    inputs.dir("src/main/resources/guide/en")
    workingDir(projectDir)
    if (isWindows) {
        commandLine("py", "-3", "scripts/test_extract_guide_segments.py")
    } else {
        commandLine("python3", "scripts/test_extract_guide_segments.py")
    }
}

val translateDocsMaskingTest = tasks.register<Exec>("translateDocsMaskingTest") {
    group = "verification"
    description = "Runs the docs translator's masking and token-leak-guard regression tests."
    inputs.files("scripts/translate_docs.py", "scripts/test_translate_docs_masking.py")
    workingDir(projectDir)
    if (isWindows) {
        commandLine("py", "-3", "scripts/test_translate_docs_masking.py")
    } else {
        commandLine("python3", "scripts/test_translate_docs_masking.py")
    }
}

val translateDocsBackendTest = tasks.register<Exec>("translateDocsBackendTest") {
    group = "verification"
    description = "Runs the docs translator's backend/batching and translation-benchmark tests."
    inputs.files(
        "scripts/translate_docs.py",
        "scripts/translate_benchmark.py",
        "scripts/translate_benchmark_samples.json",
        "scripts/test_translate_docs_backends.py"
    )
    workingDir(projectDir)
    val tests = listOf("-m", "unittest", "scripts.test_translate_docs_backends")
    if (isWindows) {
        commandLine(listOf("py", "-3") + tests)
    } else {
        commandLine(listOf("python3") + tests)
    }
}

val translateDocsChangedLinesTest = tasks.register<Exec>("translateDocsChangedLinesTest") {
    group = "verification"
    description = "Runs the docs translator's changed-lines mode tests (kept German, anchors, alignment)."
    inputs.files("scripts/translate_docs.py", "scripts/test_translate_docs_changed_lines.py")
    workingDir(projectDir)
    val tests = listOf("-m", "unittest", "scripts.test_translate_docs_changed_lines")
    if (isWindows) {
        commandLine(listOf("py", "-3") + tests)
    } else {
        commandLine(listOf("python3") + tests)
    }
}

val backfillI18nKeysTest = tasks.register<Exec>("backfillI18nKeysTest") {
    group = "verification"
    description = "Runs the i18n backfill script's additions-only regression tests."
    inputs.files("scripts/backfill_i18n_keys.py", "scripts/test_backfill_i18n_keys.py")
    inputs.dir("src/main/resources/i18n")
    workingDir(projectDir)
    if (isWindows) {
        commandLine("py", "-3", "scripts/test_backfill_i18n_keys.py")
    } else {
        commandLine("python3", "scripts/test_backfill_i18n_keys.py")
    }
}

val pacmanWorkflowContractTest = tasks.register<Exec>("pacmanWorkflowContractTest") {
    group = "verification"
    description = "Validates Pacman packaging, backfill, and release-guide workflow contracts."
    inputs.files(
        ".github/workflows/build-release.yml",
        "package/arch/PKGBUILD",
        "scripts/package-pacman.sh",
        "scripts/verify-pacman-package.sh",
        "scripts/update_release_download_guide.py",
        "scripts/test_pacman_workflow_contract.py",
        "scripts/test_update_release_download_guide.py"
    )
    workingDir(projectDir)
    val tests = listOf(
        "-m", "unittest",
        "scripts.test_pacman_workflow_contract",
        "scripts.test_update_release_download_guide"
    )
    if (isWindows) {
        commandLine(listOf("py", "-3") + tests)
    } else {
        commandLine(listOf("python3") + tests)
    }
}

tasks.named("check") {
    dependsOn(verifyJpackageStaging, "slimNativeRuntimeSmoke", packageSizeReportTest,
        guideSegmentExtractorTest, translateDocsMaskingTest, translateDocsBackendTest, translateDocsChangedLinesTest,
        backfillI18nKeysTest,
        pacmanWorkflowContractTest, verifyJavaFxDependencyAlignment)
}

tasks.register<JavaExec>("slimNativeRuntimeSmoke") {
    group = "verification"
    description = "Loads JNA, starts a real PTY and loads jSerialComm using only the target-specific repacked native JARs."
    dependsOn("testClasses", "prepareSlimRuntimeJars")
    mainClass.set("de.kortty.core.SlimNativeRuntimeSmoke")
    val withoutOriginalNativeJars = sourceSets.test.get().runtimeClasspath.filter { file ->
        !file.name.matches(Regex("jna-[0-9].*\\.jar")) &&
            !file.name.matches(Regex("pty4j-[0-9].*\\.jar")) &&
            !file.name.matches(Regex("jSerialComm-[0-9].*\\.jar"))
    }
    classpath = fileTree(slimRuntimeJarDir) { include("*.jar") } + withoutOriginalNativeJars
    jvmArgs("--enable-native-access=ALL-UNNAMED")
}

tasks.register<JavaExec>("monacoWebViewSmoke") {
    group = "verification"
    description = "Starts a small JavaFX WebView smoke view and verifies Monaco Blob workers."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.MonacoEditorPaneSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
}

val dialogPerfResults = layout.buildDirectory.dir("test-results/dialogOpenPerfSmoke")
val dialogPerfRuns = listOf("show" to "dialogOpenPerfShow", "showAndWait" to "dialogOpenPerfShowAndWait")
    .map { (mode, taskName) ->
        tasks.register<JavaExec>(taskName) {
            group = "verification"
            description = "Measures JavaFX dialog opening through the first layout pulse using ${mode}()."
            dependsOn("testClasses", "processResources")
            mainClass.set("de.kortty.ui.DialogOpenPerfSmoke")
            classpath = sourceSets.test.get().runtimeClasspath
            systemProperty("kortty.perf.openMode", mode)
            systemProperty("kortty.perf.allureResults", dialogPerfResults.get().asFile.absolutePath)
            listOf("kortty.perf.iterations", "kortty.perf.settleMs", "kortty.perf.dialogs",
                "kortty.perf.design", "kortty.perf.fontScale").forEach { key ->
                (findProperty(key) as String?)?.let { systemProperty(key, it) }
            }
            doFirst {
                val directory = dialogPerfResults.get().asFile.toPath()
                Files.deleteIfExists(directory.resolve("dialog-open-$mode-perf.json"))
                Files.deleteIfExists(directory.resolve("dialog-open-$mode-result.json"))
            }
        }
    }
dialogPerfRuns[1].configure { mustRunAfter(dialogPerfRuns[0]) }
tasks.register("dialogOpenPerfSmoke") {
    group = "verification"
    description = "Measures dialog opening with show() and showAndWait() and writes Allure Report 3 results."
    dependsOn(dialogPerfRuns)
}

tasks.register<Sync>("allureResults") {
    group = "verification"
    description = "Collects the latest TestNG and JavaFX dialog results for Allure Report 3."
    // Keep collection independent so --continue can export failed test runs as well.
    mustRunAfter(tasks.test, dialogPerfRuns)
    from(layout.buildDirectory.dir("test-results/test")) { include("TEST-*.xml") }
    from(dialogPerfResults) {
        include("dialog-open-show-*.json", "dialog-open-showAndWait-*.json")
    }
    into(layout.buildDirectory.dir("allure-results"))
}

tasks.register<JavaExec>("dialogThemeIdempotenceSmoke") {
    group = "verification"
    description = "Checks that a ThemeAwareDialog is styled exactly once per open and still restyles on a live design switch."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.DialogThemeIdempotenceSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("sessionJournalPageWebViewSmoke") {
    group = "verification"
    description = "Drives the journal page's context menu inside the real JavaFX WebView."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.SessionJournalPageWebViewSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("webFormatterSmoke") {
    group = "verification"
    description = "Formats web and SQL samples through the bundled Node-free JavaFX WebView backend."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.core.WebFormatterBackendSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("mermaidRendererSmoke") {
    group = "verification"
    description = "Renders Mermaid SVG/PNG through the bundled JavaFX WebView backend."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.core.MermaidRenderServiceSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("snippetAnalysisReportSamples") {
    group = "verification"
    description = "Writes sample before/after code-analysis reports (PDF/HTML/Markdown/JSON + page PNGs) for design review."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.core.SnippetAnalysisReportSamples")
    classpath = sourceSets.test.get().runtimeClasspath
    args(
        (project.findProperty("samplesDir") as String?)
            ?: layout.buildDirectory.dir("snippet-analysis-report-samples").get().asFile.absolutePath,
        (project.findProperty("samplesLocale") as String?) ?: "en")
}

tasks.register<JavaExec>("dialogHostTabSmoke") {
    group = "verification"
    description = "Hosts a dialog pane as a main-window tab and verifies the DialogHostTab lifecycle."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.DialogHostTabSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("logfileBadgePreviewSmoke") {
    group = "verification"
    description = "Renders all 30 terminal-log badge symbols in each of the five styles."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.LogfileBadgePreviewSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("logfileManagerSmoke") {
    group = "verification"
    description = "Opens the Logfile Manager and the log viewer against a generated set of terminal logs (plain, gzip, zstd, bzip2, a live one and a 50 MB file): listing, sorting, filtering, export, trimming, delete, search and highlighting; writes the guide screenshots."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.LogfileManagerDialogSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
    // The guide screenshots it writes must show the Normal design (AGENTS.md house style).
    systemProperty("kortty.smoke.design", "normal")
}

tasks.register<JavaExec>("sftpManagerTabSmoke") {
    group = "verification"
    description = "Drives the SFTP manager tab against a loopback SFTP server: background listing, size sort, folder re-upload, wildcard search, rename and new folder, the drag-and-drop transfers, Disconnected and Reconnect, restore at saved folders."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.SFTPManagerTabSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("uiFontScaleSmoke") {
    group = "verification"
    description = "Measures the computed font of a menu title, a label and a context-menu item " +
        "at 100% and 160% to prove the UI font scale reaches rendered text."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.UiFontScaleSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("atlantaFxDesignSmoke") {
    group = "verification"
    description = "Renders AtlantaFX Primer Dark across main, dialog and popup surfaces, " +
        "checks live Modena restore and writes build/smoke/atlantafx-*.png."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.AtlantaFxDesignSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
    jvmArgs("-Dprism.order=sw")
}

tasks.register<JavaExec>("messagingSettingsSmoke") {
    group = "verification"
    description = "Checks the Messaging settings page, persistence and live coding-agent notification toggle."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.MessagingSettingsSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
    args = listOf(layout.buildDirectory.dir("smoke").get().asFile.absolutePath)
    jvmArgs("-Dprism.order=sw")
}

tasks.register<JavaExec>("settingsTabScreenshotStage") {
    group = "documentation"
    description = "Shows a chosen Settings tab on screen for the docs screenshot capture " +
        "(-Pkortty.screenshotTabKey=settings.tab.<name>, default settings.tab.window; " +
        "-Pkortty.screenshotThemeId=<color profile id> selects a profile on Colors and Themes)."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.SettingsTabScreenshotStage")
    classpath = sourceSets.test.get().runtimeClasspath
    args = listOf((findProperty("kortty.captureDoneFlag") as String?) ?: "")
    listOf("kortty.screenshotTabKey", "kortty.screenshotPaneWidth",
           "kortty.screenshotPaneHeight", "kortty.screenshotHome", "kortty.screenshotThemeId", "kortty.screenshotOutput").forEach { key ->
        (findProperty(key) as String?)?.let { systemProperty(key, it) }
    }
}

tasks.register<JavaExec>("codeAnalysisScreenshotStage") {
    group = "documentation"
    description = "Shows the Full-code-analysis window hosted in the main window for the docs screenshot capture."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.CodeAnalysisScreenshotStage")
    classpath = sourceSets.test.get().runtimeClasspath
    args = listOf((findProperty("kortty.captureDoneFlag") as String?) ?: "")
    listOf("kortty.mainWindowWidth", "kortty.mainWindowHeight", "kortty.screenshotHome").forEach { key ->
        (findProperty(key) as String?)?.let { systemProperty(key, it) }
    }
}

tasks.register<JavaExec>("snippetManagerScreenshotStage") {
    group = "documentation"
    description = "Shows the Snippet Manager workspace (demo library, an editor tab and its analysis panel) " +
        "for the docs screenshot capture."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.SnippetManagerScreenshotStage")
    classpath = sourceSets.test.get().runtimeClasspath
    args = listOf((findProperty("kortty.captureDoneFlag") as String?) ?: "")
    listOf("kortty.workspaceWidth", "kortty.workspaceHeight", "kortty.screenshotHome").forEach { key ->
        (findProperty(key) as String?)?.let { systemProperty(key, it) }
    }
}

tasks.register<JavaExec>("snippetProjectAnalysisScreenshotStage") {
    group = "documentation"
    description = "Shows the folder (project) analysis tab or, with -Pkortty.screenshotScene=preview, the " +
        "multi-file review window, with demo data, for the docs screenshot capture."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.SnippetProjectAnalysisScreenshotStage")
    classpath = sourceSets.test.get().runtimeClasspath
    args = listOf((findProperty("kortty.captureDoneFlag") as String?) ?: "")
    listOf("kortty.screenshotScene", "kortty.workspaceWidth", "kortty.workspaceHeight",
        "kortty.previewWidth", "kortty.previewHeight").forEach { key ->
        (findProperty(key) as String?)?.let { systemProperty(key, it) }
    }
}

tasks.register<JavaExec>("mainWindowScreenshotStage") {
    group = "documentation"
    description = "Shows the main window (optionally with a menu open) for the docs screenshot " +
        "capture (-Pkortty.mainWindowMenu=menu.ai opens that menu and reports its region)."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.MainWindowScreenshotStage")
    classpath = sourceSets.test.get().runtimeClasspath
    args = listOf((findProperty("kortty.captureDoneFlag") as String?) ?: "")
    listOf("kortty.mainWindowMenu", "kortty.mainWindowWidth", "kortty.mainWindowHeight",
           "kortty.screenshotHome", "kortty.menuTriggerFlag",
           "kortty.captureTriggerFlag").forEach { key ->
        (findProperty(key) as String?)?.let { systemProperty(key, it) }
    }
}

tasks.register<JavaExec>("toolTabRenderSmoke") {
    group = "verification"
    description = "Hosts the snippet manager/editor as tabs, snapshots them and detects layout loops."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.ToolTabRenderSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("snippetWorkspaceGeometrySmoke") {
    group = "verification"
    description = "Opens the Snippet Manager window through MainWindow, resizes/moves it, closes it, and " +
        "checks that a new window (and one after an app restart) comes back at the same geometry."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.SnippetWorkspaceGeometrySmoke")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("snippetWorkspaceSmoke") {
    group = "verification"
    description = "Drives the snippet workspace: preview without editor boot, promote by typing, " +
        "dedupe across workspaces, Shortcut+S save, Esc, and vetoed/discarded closes."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.SnippetWorkspaceSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("commandPaletteSmoke") {
    group = "verification"
    description = "Drives the command palette over a focused terminal in broadcast mode: no key typed into " +
        "it reaches a pty, the chord opens and closes it without residue, Enter runs after it closed, and a " +
        "snippet row names its pane, runs on Enter and opens on Alt/Option+Enter."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.CommandPaletteSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("snippetFoldersSmoke") {
    group = "verification"
    description = "Drives the snippet folder tree and the multi-file analysis preview (tabs and tree " +
        "follow each other, the tree can be hidden, excluded files are not accepted)."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.SnippetFoldersSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("agentCompletionPopupSmoke") {
    group = "verification"
    description = "Shows the terminal AI-agent TAB history popup to verify it renders without throwing."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.TerminalAgentCompletionPopupSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("aiAgentSidePanelSmoke") {
    group = "verification"
    description = "Re-parents an AI-agent panel between bottom tabs and a side stacked dock to verify it."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.AiAgentSidePanelSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("aiAgentInputPromptSizeSmoke") {
    group = "verification"
    description = "Verifies a collapsed AI-agent panel grows to show the whole approval prompt."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.AiAgentInputPromptSizeSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("terminalSplitTransparencySmoke") {
    group = "verification"
    description = "Verifies terminal background transparency survives current and newly nested splits."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.TerminalSplitTransparencySmoke")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("terminalShortcutKeyTypedSmoke") {
    group = "verification"
    description = "Verifies shortcut-chord KEY_TYPED characters (e.g. Cmd+Shift+D) reach neither pty nor broadcast panes."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.TerminalShortcutKeyTypedSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("terminalNavigationKeysSmoke") {
    group = "verification"
    description = "Verifies navigation keys are encoded per split pane (cursor-key mode, modifiers, broadcast) while scrollback keys and the find bar stay local."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.TerminalNavigationKeysSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("terminalContextMenuActionsSmoke") {
    group = "verification"
    description = "Fires the terminal context menu's Copy, Paste, Clear Buffer, Find and Font Size entries and checks each reaches the pane (needs a display; uses the OS clipboard and restores it)."
    dependsOn("testClasses", "processResources")
    mainClass.set("com.sithtermfx.ui.split.TerminalContextMenuActionsSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("terminalLinksSmoke") {
    group = "verification"
    description = "Clicks an OSC 8 link and a plain-text URL in a real terminal pane and checks they open only on a single, still Cmd/Ctrl+click, while plain double and triple clicks select; hovers them and checks the cursor, the underline in the LINKS layer, the target tooltip and the host-mismatch question; right-clicks them and checks Open Link and Copy Link Address lead the context menu; runs quick select and checks its labels, copy, Shift-open and that none of its keys reach the program; with a file handler, checks that a printed path and an OSC 8 file link open through it on a Cmd/Ctrl+click, the context menu and Shift with a label, and that a file link of another host does not (needs a display)."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.TerminalLinksSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("shellIntegrationPromptSmoke") {
    group = "verification"
    description = "Feeds shell output with OSC 133 marks into a real terminal pane and checks that Cmd/Ctrl+Shift+Up and Down jump between its prompts without reaching the program, that a jump starts from a view scrolled by hand, and that the keys reach the program without marks, on the alternate screen and with shell integration off, and that a SCO ANSI pane jumps too while its scrollback keys still reach the program (needs a display)."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.ShellIntegrationPromptSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("terminalSplitCloseButtonSmoke") {
    group = "verification"
    description = "Splits and closes terminal panes and checks each pane keeps its overlay host and shows its close button only while it has a sibling (needs a display)."
    dependsOn("testClasses", "processResources")
    mainClass.set("com.sithtermfx.ui.split.TerminalSplitCloseButtonSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("paneKeyboardSmoke") {
    group = "verification"
    description = "Splits a terminal into a 2x2 grid with the base stylesheet and checks the focus ring and accessible name of every pane, that the ring is drawn only on the focused pane, that the pane focus moves to each neighbour, stops at the edges and wraps for next/previous without resizing a terminal, that a zoomed pane fills the split pane with its badge while the hidden panes keep their size and the dividers come back however the zoom ends, and that one pane shows no ring; pass a PNG path via --args to save a snapshot (and a -zoomed one) (needs a display)."
    dependsOn("testClasses", "processResources")
    mainClass.set("com.sithtermfx.ui.split.PaneKeyboardSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("paneConnectionFrameSmoke") {
    group = "verification"
    description = "Splits a terminal with the base stylesheet, marks one pane as running another connection and checks that it shows a 3 px frame of that color at its edge with the focus ring inside it, names the connection for screen readers, resizes no terminal, keeps the frame through a further split and alone in the tab, hides every focus ring (also on a pane split meanwhile) but not the frame while the ring is switched off, and drops the frame when the marks are cleared; pass a PNG path via --args to save a snapshot (needs a display)."
    dependsOn("testClasses", "processResources")
    mainClass.set("com.sithtermfx.ui.split.PaneConnectionFrameSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("transparentSplitDividerSmoke") {
    group = "verification"
    description = "Splits a terminal twice under the AtlantaFX Primer Dark design over a red backdrop, turns the split pane see-through with a divider fill and checks that every divider (also one created afterwards) is drawn in that fill at full opacity with no backdrop showing through, and that leaving transparent mode restores the design's divider; pass a PNG path via --args to save a snapshot (needs a display)."
    dependsOn("testClasses", "processResources")
    mainClass.set("com.sithtermfx.ui.split.TransparentSplitDividerSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("connectionGroupColorSmoke") {
    group = "verification"
    description = "Shows the Connection Manager tree with a colored folder and checks that the folder shows a dot of its color with a tooltip and screen-reader text naming it, that folders without a color of their own show none, that the folder menu offers Tab Color..., and that the folder color dialog names an inherited color and returns the choice on OK and nothing on Cancel; pass a directory via --args to save PNG snapshots (needs a display)."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.ConnectionGroupColorSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("splitLayoutRestoreSmoke") {
    group = "verification"
    description = "Connects a local-shell tab and, once its first session is up, rebuilds a saved four-pane split layout around its first pane, the panes connecting in the background without a dialog, and checks that every pane opened, that the live layout has the saved tree with every saved divider and that the FX thread kept answering; pass a PNG path via --args to save a snapshot (needs a display)."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.SplitLayoutRestoreSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("sessionJournalPaneScopeSmoke") {
    group = "verification"
    description = "Checks shared journals for selected terminals and future splits using local demo shells."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.SessionJournalPaneScopeSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("restoreAttentionBarSmoke") {
    group = "verification"
    description = "Shows the restore bar in a window's status bar as an opened project leaves it (tabs waiting for a password and the vault, one blocked, one gone) and checks its counts, its Connect, Unlock Vault, Details and Dismiss actions, the greyed-out actions while Connect asks and that a hidden bar takes no room; pass a PNG path via --args to save a snapshot (needs a display)."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.RestoreAttentionBarSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("sessionRestoreOfferBarSmoke") {
    group = "verification"
    description = "Shows the startup offer of the previous session above a window's status line and checks its prompt with the window and tab counts, its Restore and Dismiss actions, the note after a crash and that a hidden offer takes no room; pass a PNG path via --args to save a snapshot (needs a display)."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.SessionRestoreOfferBarSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("multiExecSmoke") {
    group = "verification"
    description = "Lets three panes of two tabs take part in multi-exec, one of them with a connection whose writes never return, and checks that typed keys and Enter reach the member in the other tab while the FX thread keeps answering, that a pane outside multi-exec and one its tab's guard holds back get nothing, that the members show the badge and the status chip counts panes and tabs, and that Stop and closing a pane take panes out; pass a PNG path via --args to save a snapshot (needs a display)."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.MultiExecSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("sessionIsolationSmoke") {
    group = "verification"
    description = "Opens four local-shell tabs (sandbox + incognito, own process, none, and one opened with a requested sandbox as tab create --isolation does) and checks the filled shield and the spy, the outline shield and no marker, their screen-reader texts, and that the sandboxed shell cannot read korTTY's configuration folder while the unisolated one can; pass a PNG path via --args to save a snapshot (needs a display and a working sandbox, skips otherwise)."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.SessionIsolationSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("aiManagerTabCssSmoke") {
    group = "verification"
    description = "Opens the AI Manager under every app design and fails on JavaFX CSS warnings for the selected tab."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.AiManagerTabCssSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("aiManagerModelComboSmoke") {
    group = "verification"
    description = "Selects a model in the real AI Manager model picker to verify the choice sticks."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.AiManagerModelComboSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("aiManagerReasoningPersistenceSmoke") {
    group = "verification"
    description = "Loads AI Manager profiles and verifies the stored reasoning level survives loading, profile switching and the close-time snapshot."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.AiManagerReasoningPersistenceSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("aiManagerInternetLockSmoke") {
    group = "verification"
    description = "Verifies the AI Manager locks the internet mode of native Anthropic profiles to Disabled as the API URL changes, without forcing it onto other profiles while one is loading."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.AiManagerInternetLockSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("aiManagerRequestTimeoutSmoke") {
    group = "verification"
    description = "Verifies the AI Manager keeps \"follow the global timeout\" and \"never time out\" apart across loading, profile switching and the close-time snapshot."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.AiManagerRequestTimeoutSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("inputHardeningSelectorSmoke") {
    group = "verification"
    description = "Verifies the Input hardening panel's master toggle gates the sub-option grid, the size row and the per-run config."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.InputHardeningSelectorSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("targetLanguageSelectorSmoke") {
    group = "verification"
    description = "Verifies the language-migration panel never offers a whole-script migration for a pipeline and never preselects a platform conversion."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.TargetLanguageSelectorSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("aiManagerNavigationSmoke") {
    group = "verification"
    description = "Moves focus into AI Manager content and verifies the selected primary tab remains visibly marked."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.AiManagerNavigationSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("aiManagerTextContrastSmoke") {
    group = "verification"
    description = "Renders the AI Manager on Primer Dark chrome and fails on hint/label text that " +
        "falls back to an unreadable fill; writes build/smoke/ai-manager-text-contrast.png."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.AiManagerTextContrastSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
    jvmArgs("-Dprism.order=sw")
}

tasks.register<JavaExec>("localAiWizardEmbeddingSmoke") {
    group = "verification"
    description = "Opens the local-AI setup wizard and verifies the embedding role offers the full model catalog."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.LocalAiSetupWizardEmbeddingSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("savedChatsDialogSmoke") {
    group = "verification"
    description = "Opens the standalone saved-chats window and verifies its two primary tabs render."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.SavedChatsDialogSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("localModelDownloadStatusSmoke") {
    group = "verification"
    description = "Renders synthetic local-model download progress and verifies the fixed bottom status panel."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.LocalModelDownloadStatusSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("mainWindowTranslationIndicatorSmoke") {
    group = "verification"
    description = "Renders the main window while a guide translation runs and checks the menu-bar indicator."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.MainWindowTranslationIndicatorSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
    environment("TEST_MODE_KORTTY", "1")
    standardOutput = System.out
    errorOutput = System.err
}

tasks.register<JavaExec>("translationTabSmoke") {
    group = "verification"
    description = "Builds the Settings Translation tab and asserts the guide-translation section is present and wired."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.TranslationTabSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("generatedGuideRenderSmoke") {
    group = "verification"
    description = "Generates a guide language into build/smoke and verifies it renders with its own styling in a WebView."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.GeneratedGuideRenderSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
    standardOutput = System.out
    errorOutput = System.err
}

tasks.register<JavaExec>("guideTranslationBench") {
    group = "verification"
    description = "Measures speed and quality of translating the bundled guide with the configured local AI profile."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.core.GuideTranslationBench")
    classpath = sourceSets.test.get().runtimeClasspath
    // A local model is slow; let the reader watch instead of buffering for minutes.
    standardOutput = System.out
    errorOutput = System.err
}

tasks.register<JavaExec>("i18nTranslationBench") {
    group = "verification"
    description = "Measures speed and quality of translating the UI language bundle with the configured local AI profile."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.core.I18nTranslationBench")
    classpath = sourceSets.test.get().runtimeClasspath
    // A local model is slow; let the reader watch instead of buffering for minutes.
    standardOutput = System.out
    errorOutput = System.err
}

tasks.register<JavaExec>("guideAskPanelSmoke") {
    group = "verification"
    description = "Renders the guide AI-search panel with a sample answer and snapshots it to build/smoke/guide-ask-panel.png. " +
        "Pass --args=\"200\" for the guide text size in percent (checks that the panel chrome scales too)."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.GuideAskPanelSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("guideImageZoomSmoke") {
    group = "verification"
    description = "Clicks a screenshot in the BUNDLED guide inside a WebView and verifies the click-to-enlarge overlay opens and zooms. " +
        "Run ./gradlew stageGuideIntoResources first so the bundled guide carries the current script."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.GuideImageZoomSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("guideBackgroundVisibilitySmoke") {
    group = "verification"
    description = "Verifies the guide WebView remains rendered after the window stays in the background."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.GuideBackgroundVisibilitySmoke")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("swarmStatusStripSmoke") {
    group = "verification"
    description = "Renders the AI-swarm status strip in every agent state and snapshots it to build/smoke/swarm-strip-*.png."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.SwarmStatusStripSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("codingAgentUiSmoke") {
    group = "verification"
    description = "Builds the Coding Agents panel, status strip, dock manager, dashboard rows and app-icon " +
        "badge headless against a harness scenario, exercises quick keys and prompt box and writes " +
        "build/smoke/coding-agent-*.png."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.CodingAgentUiSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
    jvmArgs("-Dprism.order=sw", "--enable-native-access=ALL-UNNAMED")
    systemProperty("kortty.smoke.outputDir", layout.buildDirectory.dir("smoke").get().asFile.absolutePath)
}

tasks.register<JavaExec>("aiChatRedesignSmoke") {
    group = "verification"
    description = "Renders the redesigned AI chat for every color profile and snapshots it to build/smoke/ai-chat-*.png."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.AiChatRedesignSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("automationJournalPaneSmoke") {
    group = "verification"
    description = "Renders the session-journal-per-run editor and its cost warning to build/smoke/automation-journal-*.png."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.AutomationJournalPaneSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
    args(providers.gradleProperty("smokeLanguage").getOrElse("de"))
}

tasks.register<JavaExec>("dialogGeometryShowAndWaitSmoke") {
    group = "verification"
    description = "Checks that a modal dialog opened with showAndWait() comes back at its stored geometry."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.DialogGeometryShowAndWaitSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("aiChatPreviewSmoke") {
    group = "verification"
    description = "Checks AI chat Markdown previews and user-controlled auto-scrolling on JavaFX."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.AiChatPreviewSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
    jvmArgs("-Dprism.order=sw")
}

tasks.register<JavaExec>("resourcesTabSmoke") {
    group = "verification"
    description = "Renders Settings > Resources, asserts the max-heap line for every profile, snapshots to build/smoke/resources-tab.png."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.ResourcesTabSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("keyboardTabSmoke") {
    group = "verification"
    description = "Drives Settings > Keyboard on the real dialog: recorder key presses, Escape, a conflict that blocks Save, and the overrides reaching the global settings."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.KeyboardTabSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("quickConnectScrollSmoke") {
    group = "verification"
    description = "Expands Quick Connect's collapsible sections in a short window and asserts the content scroll bar engages; snapshots build/smoke/quick-connect-scroll.png."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.QuickConnectScrollSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("firstRunSetupDialogSmoke") {
    group = "verification"
    description = "Builds the real first-run master-password dialog and asserts the anonymous-statistics box is pre-selected; snapshots build/smoke/first-run-setup-dialog.png."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.FirstRunSetupDialogSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("knownHostsDialogSmoke") {
    group = "verification"
    description = "Seeds a temporary host-key store, filters and removes an entry in the real Known Hosts dialog, checks the policy lock, and drives the changed-key review/replace confirmation; snapshots build/smoke/known-hosts-dialog.png and the host-key alerts."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.KnownHostsDialogSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("vaultUnlockDialogSmoke") {
    group = "verification"
    description = "Opens the mid-session vault-unlock dialog against a locked temp profile, enters a wrong and the right password and asserts the vault unlocks; snapshots build/smoke/vault-unlock-dialog.png."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.VaultUnlockDialogSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("updateDownloadCompleteSmoke") {
    group = "verification"
    description = "Renders the update 'download complete' dialog and snapshots it to build/smoke/update-download-complete.png."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.UpdateDownloadCompleteSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("snippetAnalysisPanelSizingSmoke") {
    group = "verification"
    description = "Shrinks a snippet editor with its Full-code-analysis side panel open (window and tab mode) and verifies Apply selected and Export stay on screen."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.SnippetAnalysisPanelSizingSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
    environment("TEST_MODE_KORTTY", "1")
}

tasks.register<JavaExec>("analysisCategoryIconRender") {
    group = "verification"
    description = "Renders the Full-code-analysis category glyphs through JavaFX SVGPath to build/smoke/analysis-category-icons.png."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.AnalysisCategoryIconRender")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("snippetAiDialogsSmoke") {
    group = "verification"
    description = "Builds the unified snippet AI dialogs (review, describe, alternatives, diff) with the profile picker and re-run enabled and snapshots each to build/smoke/snippet-ai-*.png."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.SnippetAiDialogsSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("snippetAnalysisContentLimitSmoke") {
    group = "verification"
    description = "Builds the Snippet Editor settings control for the stored script size per analysis with real JavaFX controls for no policy, a policy cap and a policy ban, and checks the offered sizes, the lock and what would be stored."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.SnippetAnalysisContentLimitControlSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("snippetDiagramZoomSmoke") {
    group = "verification"
    description = "Opens the Full-code-analysis diagram in its zoom window by clicking it and via the Enlarge button, checks the keyboard zoom, that the AI is not asked again, and that the window closes with the editor."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.SnippetDiagramZoomWindowSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("asciiArtDialogSmoke") {
    group = "verification"
    description = "Builds the ASCII Art dialog owner-less, fills both previews (FIGlet banner, locally rendered AI picture), exercises the copy-format row and snapshots the pane to build/smoke/ascii-art-*.png."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.AsciiArtDialogSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("snippetCompletionSmoke") {
    group = "verification"
    description = "Drives the snippet editor's Monaco code completion end to end (Shift+TAB/menu list with local and AI rows, verbatim multi-line accept, TAB/Esc through the JavaFX event chain, ghost text, cancel and close paths) against a stubbed AI provider and snapshots the list and the ghost text to build/smoke/snippet-completion-*.png."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.SnippetCompletionSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("generateDesignPreviews") {
    group = "build"
    description = "Renders the Settings > Appearance preview thumbnails for every app design via Scene.snapshot."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.AppDesignPreviewGenerator")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("terminalEffectPreviewSmoke") {
    group = "verification"
    description = "Starts every built-in terminal effect preview and snapshots each to build/smoke/terminal-effect-<id>.png."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.TerminalEffectPreviewSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("generateAiSkillsTabScreenshot") {
    group = "build"
    description = "Renders the AI Manager > AI Skills screenshot for the manual via Node.snapshot."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.AiSkillsTabScreenshotGenerator")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("generateExternalAiSkillsScreenshots") {
    group = "build"
    description = "Renders the AI Skills > External, import and providers screenshots for the manual via Node.snapshot."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.ExternalAiSkillsScreenshotGenerator")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("generateAiMemoryScreenshots") {
    group = "build"
    description = "Renders the AI memory tab, triage card, rule proposal, sent-context and skill statistics screenshots for the manual via Node.snapshot."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.AiMemoryScreenshotGenerator")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("generateAiManagerGeneralTabScreenshot") {
    group = "build"
    description = "Renders the AI Manager > General screenshot for the manual via Node.snapshot."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.AiManagerGeneralTabScreenshotGenerator")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("generateAiProfilesTabScreenshot") {
    group = "build"
    description = "Renders the AI Manager > Profiles screenshot for the manual via Node.snapshot."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.AiProfilesTabScreenshotGenerator")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("generateSessionJournalScreenshots") {
    group = "build"
    description = "Renders the journal export-options and marker screenshots for the manual."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.SessionJournalScreenshotGenerator")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("generateSessionJournalManagerScreenshot") {
    group = "build"
    description = "Renders the Session Journals manager screenshot for the manual via Node.snapshot."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.SessionJournalManagerScreenshotGenerator")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("generateConnectionManagerScreenshots") {
    group = "build"
    description = "Renders the Connection Manager list and map screenshots for the manual via Node.snapshot."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.ConnectionManagerScreenshotGenerator")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("generateMonitoringScreenshot") {
    group = "documentation"
    description = "Captures live SSH monitoring against a disposable SSH server using a provisioned test key."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.MonitoringScreenshotGenerator")
    classpath = sourceSets.test.get().runtimeClasspath
    doFirst {
        val port = providers.gradleProperty("kortty.monitor.port").get()
        val key = providers.gradleProperty("kortty.monitor.key").get()
        val knownHosts = providers.gradleProperty("kortty.monitor.knownHosts").get()
        val output = providers.gradleProperty("kortty.monitor.output").orElse("build/reports/monitoring.png").get()
        args(port, key, knownHosts, output)
    }
}

tasks.register<JavaExec>("mapGroupOpenSmoke") {
    group = "verification"
    description = "Tests map group actions and all layouts with four live SSH sessions; captures the UI."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.MapGroupOpenSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
    doFirst {
        args(providers.gradleProperty("kortty.mapGroup.port").get(),
            providers.gradleProperty("kortty.mapGroup.key").get(),
            providers.gradleProperty("kortty.mapGroup.knownHosts").get(),
            providers.gradleProperty("kortty.mapGroup.out").orElse("build/reports/map-group").get(),
            providers.gradleProperty("kortty.mapGroup.language").orElse("de").get())
    }
}

tasks.register<JavaExec>("generateLocalModelsTabScreenshot") {
    group = "build"
    description = "Renders the AI Manager > Local Models screenshot (local-models.png) for the manual via Node.snapshot."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.LocalModelsTabScreenshotGenerator")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("generateTerminalEffectsScreenshot") {
    group = "build"
    description = "Renders the Terminal Effects manager screenshot for the manual via Node.snapshot."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.TerminalEffectsScreenshotGenerator")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("generateAiAgentDesignScreenshots") {
    group = "build"
    description = "Renders the AI Manager's AI Agent Design screenshots for the manual " +
        "(app-docs/screenshots/plugins/ai-agent-design*.png) via Node.snapshot."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.AiAgentDesignScreenshotGenerator")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("aiAgentDesignPreviewSmoke") {
    group = "verification"
    description = "Headed smoke: opens AI Agent Design in the AI Manager, plays the preview and snapshots it to build/smoke."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.AiAgentDesignPreviewSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("generateHighlightRulesScreenshot") {
    group = "build"
    description = "Renders the highlight rule-set editor screenshot for the manual " +
        "(app-docs/screenshots/highlighting/rules-dialog.png) headless via Node.snapshot."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.HighlightRulesScreenshotGenerator")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("generateHighlightingTerminalScreenshot") {
    group = "build"
    description = "Renders the manual's keyword highlighting picture " +
        "(app-docs/screenshots/highlighting/terminal-highlighting.png): three real terminal panes with demo " +
        "output, one per built-in rule set, captured via Node.snapshot."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.HighlightingTerminalScreenshotGenerator")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("generateCodingAgentScreenshots") {
    group = "build"
    description = "Renders the Coding Agents panel, status strip, dashboard rows and app-icon badge " +
        "screenshots for the manual (app-docs/screenshots/coding-agents/) headless via Scene.snapshot."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.CodingAgentScreenshotGenerator")
    classpath = sourceSets.test.get().runtimeClasspath
    jvmArgs("-Dprism.order=sw", "--enable-native-access=ALL-UNNAMED")
    systemProperty("kortty.screenshot.outputDir",
        layout.projectDirectory.dir("app-docs/screenshots/coding-agents").asFile.absolutePath)
}

tasks.register<JavaExec>("generatePrivacyTabScreenshot") {
    group = "build"
    description = "Renders the Settings > Privacy tab screenshot for the manual via Scene.snapshot."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.PrivacyTabScreenshotGenerator")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("generateTerminalTabScreenshot") {
    group = "build"
    description = "Renders the Settings > Terminal tab screenshot for the manual via Scene.snapshot."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.TerminalTabScreenshotGenerator")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("iconToolbarSmoke") {
    group = "verification"
    description = "Exercises the real icon toolbar with isolated demo settings and renders light/dark/customization screenshots."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.IconToolbarSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("groupedTabPaneSmoke") {
    group = "verification"
    description = "Checks grouped session tab headers and captures the tab bar for the guide."
    dependsOn("testClasses")
    mainClass.set("de.kortty.ui.GroupedTabPaneSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
    jvmArgs("-Dprism.order=sw", "--enable-native-access=ALL-UNNAMED")
}

tasks.register<JavaExec>("generateWindowTabScreenshot") {
    group = "build"
    description = "Renders the Settings > Window tab screenshot for the manual via Scene.snapshot."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.WindowTabScreenshotGenerator")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("generateKeyboardTabScreenshot") {
    group = "build"
    description = "Renders the Settings > Keyboard tab screenshot for the manual via Scene.snapshot."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.KeyboardTabScreenshotGenerator")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("generatePasteConfirmationScreenshot") {
    group = "build"
    description = "Renders the paste confirmation dialog screenshot for the manual via Scene.snapshot."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.PasteConfirmationScreenshotGenerator")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("generateAiChatCodeBlockScreenshot") {
    group = "build"
    description = "Renders the AI chat code block with its Insert and Run buttons for the manual via Scene.snapshot."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.AiChatCodeBlockScreenshotGenerator")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("generateSftpSettingsTabScreenshot") {
    group = "build"
    description = "Renders the Settings > SFTP Manager tab screenshot for the manual via Scene.snapshot."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.SftpSettingsTabScreenshotGenerator")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("generateSftpTransferScreenshots") {
    group = "build"
    description = "Renders the SFTP transfer list and \"File already exists\" dialog screenshots for the manual " +
        "(app-docs/screenshots/sftp/sftp-transfer-list.png, sftp-conflict-dialog.png) via Node.snapshot."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.SftpTransferScreenshotGenerator")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("generateSftpManagerScreenshots") {
    group = "build"
    description = "Renders the SFTP manager, its Set Owner/Permissions, archive and synchronize dialogs and a folder " +
        "comparison for the manual (app-docs/screenshots/sftp/) against a loopback SFTP server with demo data, " +
        "checking sort groups, hidden files, the active panel, owner names, folder sizes, the path bar, the " +
        "permission checkboxes and compare-and-synchronize on the way."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.SftpManagerScreenshotGenerator")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("generateRemoteSidebarScreenshot") {
    group = "build"
    description = "Renders the remote files sidebar beside a terminal pane with demo data for the manual " +
        "(app-docs/screenshots/terminal/remote-sidebar.png) via Node.snapshot."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.RemoteSidebarScreenshotGenerator")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("generateShellIntegrationSetupScreenshot") {
    group = "build"
    description = "Renders the Set Up Shell Integration window screenshot for the manual " +
        "(app-docs/screenshots/main/shell-integration-setup.png) via Node.snapshot."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.ShellIntegrationSetupScreenshotGenerator")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.jar {
    val implementationTitle = project.name
    val implementationVersion = project.version
    val runtimeClasspath = configurations.runtimeClasspath
    doFirst {
        manifest {
            attributes(
                "Main-Class" to "de.kortty.KorTTYApplication",
                "Implementation-Title" to implementationTitle,
                "Implementation-Version" to implementationVersion,
                // Class-Path for all dependencies (resolved at execution time)
                "Class-Path" to runtimeClasspath.get().files.joinToString(" ") { it.name }
            )
        }
    }
    from(layout.projectDirectory.file("LICENSE")) {
        into("META-INF")
        rename { "LICENSE-korTTY" }
    }
}

if (isMac) {
    tasks.register<Exec>("runMacApp") {
        group = "application"
        description = "Build the macOS app bundle with jpackage and open the generated .app."
        dependsOn("jpackage")

        val appBundle = jpackageDir.get().asFile.resolve("korTTY.app")
        commandLine("open", appBundle.absolutePath)
    }
}

tasks.register<JavaExec>("dialogFirstOpenFitSmoke") {
    group = "verification"
    description = "Opens the Connection Manager, AI Manager and Tools windows with no remembered geometry " +
        "(a fresh install) and fails on any label drawn cut short; writes build/smoke/first-open/*.png."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.DialogFirstOpenFitSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
    listOf("kortty.fit.language", "kortty.fit.dialogs", "kortty.fit.fontScale").forEach { key ->
        providers.gradleProperty(key).orNull?.let { systemProperty(key, it) }
    }
}

tasks.register<JavaExec>("connectionEditorOwnerSmoke") {
    group = "verification"
    description = "Opens the connection editor from a live Connection Manager (new and existing, Cancel and " +
        "Save) and fails unless the editor is owned by the manager — owned by the main window it beeped on close."
    dependsOn("testClasses", "processResources")
    mainClass.set("de.kortty.ui.ConnectionEditorOwnerSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
}

tasks.register<JavaExec>("closeConfirmationSmoke") {
    group = "verification"
    description = "Checks Close All Tabs, cancellation and repeated close requests in a live window."
    dependsOn(tasks.testClasses)
    mainClass.set("de.kortty.ui.CloseConfirmationSmoke")
    classpath = sourceSets.test.get().runtimeClasspath
}

// Interactive guide. Capture from the test runtime, never from an installed korTTY.
// Separate from processResources: testClasses already depends on the application's resources.
val mockRoot = layout.buildDirectory.dir("docMockups").get().asFile
val mockTools = file("scripts/doc-mockups")
val mockPythonOverride = providers.gradleProperty("docMockups.python").orNull
val mockPython = mockPythonOverride ?: mockRoot.resolve(
    if (isWindows) "venv/Scripts/python.exe" else "venv/bin/python"
).absolutePath
val setupMockups = tasks.register("setupDocMockups") {
    group = "documentation"
    onlyIf { mockPythonOverride == null }
    inputs.files(mockTools.resolve("requirements.txt"), file("app-docs/site/requirements.txt"))
    outputs.files(mockRoot.resolve("venv/ready"), mockRoot.resolve(if (isWindows) "venv/Scripts/python.exe" else "venv/bin/python"))
    doLast {
        val venv = mockRoot.resolve("venv")
        val bootstrap = if (isWindows) "py" else "python3"
        check(runDocsCommand(rootDir, emptyMap(), bootstrap, "-m", "venv", venv.absolutePath) == 0)
        check(runDocsCommand(rootDir, emptyMap(), mockPython, "-m", "pip", "install", "-r",
            mockTools.resolve("requirements.txt").absolutePath) == 0)
        venv.resolve("ready").writeText("ok")
    }
}

val mockScenes = providers.fileContents(layout.projectDirectory.file("scripts/doc-mockups/scenes.json"))
    .asText.map { groovy.json.JsonSlurper().parseText(it) as Map<*, *> }
val mockBatches = mapOf(
    "Dialogs" to "DocDialogCapture",
    "Settings" to "DocFeatureCapture",
    "Assistant" to "DocFeatureCapture",
    "Tools" to "DocFeatureCapture",
    "Terminal" to "DocFeatureCapture",
    "Browser" to "RemoteSidebarScreenshotGenerator",
    "Transfer" to "SftpManagerScreenshotGenerator"
)
val captureDocMockups = listOf("de", "en").flatMap { language ->
    mockBatches.map { (batch, runner) ->
        tasks.register<JavaExec>("captureDoc$batch${if (language == "en") "En" else ""}") {
            group = "documentation"
            dependsOn(tasks.testClasses)
            classpath = sourceSets["test"].runtimeClasspath
            mainClass.set("de.kortty.ui.$runner")
            val output = mockRoot.resolve(if (language == "en") "en/captures/$batch" else "captures/$batch")
            val scenes = mockScenes.get().values.map { it as Map<*, *> }
            val names = scenes.filter { it["batch"] == batch }.map { it["id"].toString() }
            check(names.isNotEmpty())
            inputs.property("sceneIds", names)
            if (runner == "DocFeatureCapture") args(names)
            inputs.property("guideVersion", project.version.toString())
            outputs.dir(output)
            timeout.set(Duration.ofMinutes(4))
            jvmArgs("--enable-native-access=ALL-UNNAMED")
            systemProperty("kortty.screenshot.lang", language)
            lateinit var sandbox: File
            doFirst {
                sandbox = Files.createTempDirectory(temporaryDir.toPath(), "profile-").toFile()
                workingDir(sandbox)
                for (key in listOf("user.home", "java.io.tmpdir", "kortty.screenshot.outDir")) {
                    systemProperty(key, sandbox.absolutePath)
                }
                environment("TEMP", sandbox.absolutePath)
                environment("TMP", sandbox.absolutePath)
                // The sandbox is task-owned. Publish the batch only after a successful JVM exit.
                val fresh = sandbox.resolve("frames")
                systemProperty("kortty.doc.output", fresh.absolutePath)
            }
            doLast {
                project.sync {
                    from(sandbox.resolve("frames"))
                    into(output)
                }
                check(sandbox.deleteRecursively())
            }
        }
    }
}

fun mockCommand(taskName: String, action: String, descriptionText: String) =
    tasks.register<Exec>(taskName) {
        group = "documentation"
        description = descriptionText
        dependsOn(setupMockups)
        inputs.dir(mockTools)
        inputs.property("guideVersion", project.version.toString())
        inputs.property("python", mockPython)
        commandLine(mockPython, "-B", mockTools.resolve("build.py"), action, mockRoot, project.version)
    }
val generateDocMockups = mockCommand("generateDocMockups", "generate", "Export animated SVG scenes from live JavaFX controls.")
generateDocMockups.configure {
    dependsOn(captureDocMockups)
    inputs.dir(mockRoot.resolve("en/captures"))
    outputs.dir(mockRoot.resolve("en/generated"))
    inputs.dir(mockRoot.resolve("captures"))
    outputs.dir(mockRoot.resolve("generated"))
}
val generateDocComparison = mockCommand("generateDocComparison", "compare", "Create the offline original / mockup viewer.")
generateDocComparison.configure {
    dependsOn(generateDocMockups)
    inputs.dir(mockRoot.resolve("generated"))
    inputs.dir(mockRoot.resolve("en/generated"))
    outputs.file(mockRoot.resolve("en/comparison.html"))
    outputs.file(mockRoot.resolve("comparison.html"))
}
val verifyDocMockups = mockCommand("verifyDocMockups", "verify", "Check coverage, targets and render every step in Chrome.")
verifyDocMockups.configure {
    dependsOn(generateDocComparison)
    inputs.file(mockRoot.resolve("comparison.html"))
    inputs.dir(mockRoot.resolve("generated"))
    inputs.dir("app-docs/site/docs/en/features")
    inputs.dir(mockRoot.resolve("en/generated"))
    inputs.file(mockRoot.resolve("en/comparison.html"))
    outputs.file(mockRoot.resolve("en/verification.json"))
    outputs.file(mockRoot.resolve("verification.json"))
}
val renderDocumentation = mockCommand("renderDocumentation", "site", "Render the interactive German and English guides.")
renderDocumentation.configure {
    dependsOn(verifyDocMockups)
    inputs.dir(mockRoot.resolve("generated"))
    inputs.dir("app-docs/diagrams")
    inputs.files(fileTree("app-docs/site/docs/de") { include("**/*.md") })
    inputs.dir(mockRoot.resolve("en/generated"))
    inputs.files(fileTree("app-docs/site/docs/en") { include("**/*.md", "assets/stylesheets/**", "assets/javascripts/**") })
    inputs.file("scripts/build-docs-site.py")
    outputs.dir(mockRoot.resolve("en/site"))
    outputs.dir(mockRoot.resolve("site"))
}
fun guideAudit(name: String, script: String, details: String) = tasks.register<Exec>(name) {
    group = "verification"
    description = details
    dependsOn(renderDocumentation)
    val site = mockRoot.resolve("site")
    inputs.dir(site)
    if (name == "verifyDocZoom") inputs.dir(mockRoot.resolve("en/site"))
    inputs.files(mockTools.resolve(script), mockTools.resolve("audit_tables.js"))
    commandLine(mockPython, "-B", mockTools.resolve(script), site)
}

val verifyDocTables = guideAudit("verifyDocTables", "audit_tables.py", "Check every handbook table at four viewport widths.")
val verifyDocDiagrams = guideAudit("verifyDocDiagrams", "audit_diagrams.py", "Check SVG text bounds and straight connectors in both themes.")
val verifyDocZoom = guideAudit("verifyDocZoom", "audit_zoom.py", "Check diagram controls, mockup rendering and zoom in the handbook.")
val buildDocumentation = tasks.register("buildDocumentation") {
    group = "documentation"
    description = "Build and verify the interactive German and English guides and comparisons."
    dependsOn(verifyDocTables, verifyDocDiagrams, verifyDocZoom)
}
if (providers.gradleProperty("docMockups").orNull?.toBooleanStrict()
        ?: ((isWindows || osName.contains("mac") || System.getenv("DISPLAY") != null) && System.getenv("CI") == null)) {
    tasks.named("build") { dependsOn(buildDocumentation) }
}

// Update the checked-in guides only after all capture and browser checks pass.
// Regular jars, IDE runs and headless packaging use these resources directly.
val stageEnglishWalkthroughs = tasks.register<Sync>("stageEnglishWalkthroughs") {
    dependsOn(buildDocumentation)
    from(mockRoot.resolve("en/site"))
    into(guideResourcesDir.dir("en"))
    exclude("**/sitemap.xml", "**/sitemap.xml.gz")
}

tasks.register<Sync>("stageInteractiveGuide") {
    group = "documentation"
    description = "Refresh the bundled handbooks and their reviewed JavaFX scenes."
    dependsOn(stageEnglishWalkthroughs)
    from(mockRoot.resolve("site"))
    into(guideResourcesDir.dir("de"))
    exclude("**/sitemap.xml", "**/sitemap.xml.gz")
}

if (providers.gradleProperty("docMockups.bundle").orNull.toBoolean()) {
    tasks.jar {
        dependsOn(buildDocumentation)
        val generatedGuide = mockRoot.resolve("site")
        val englishGuide = mockRoot.resolve("en/site")
        eachFile {
            if ((path.startsWith("guide/de/") && !file.toPath().startsWith(generatedGuide.toPath())) ||
                (path.startsWith("guide/en/") && !file.toPath().startsWith(englishGuide.toPath()))) {
                exclude()
            }
        }
        from(generatedGuide) { into("guide/de") }
        from(englishGuide) { into("guide/en") }
    }
}
