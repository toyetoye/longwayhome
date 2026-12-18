package verification;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

/**
 * G19 pure-JDK bytecode constant-pool scanner.
 *
 * <p>Enforces:
 * 1) Designated L1-L3 pure-JDK classes (and their inner classes) contain zero bytecode type references
 *    to {@code com/badlogic/}, {@code android/}, {@code androidx/}, or {@code org/lwjgl/}.
 * 2) All classes in {@code core} contain zero bytecode type references to {@code android/},
 *    {@code androidx/}, {@code com/badlogic/gdx/backends/}, or {@code org/lwjgl/}.
 */
public final class ArchitectureVerification {
    private static final String CORE_PACKAGE_PREFIX = "com/sprocky/longwayhome/core/";

    private static final Set<String> DESIGNATED_PURE_JDK = new HashSet<>(Arrays.asList(
            "BendTable",
            "BodyResponse",
            "CameraDirector",
            "CameraInputs",
            "CameraPose",
            "CapturePlatform",
            "CaptureRequest",
            "ChapterPlan",
            "CityCalendar",
            "CityPack",
            "CityWeather",
            "Compat",
            "ContentTier",
            "CorridorJson",
            "Entitlements",
            "FlagSet",
            "GaitPose",
            "Grants",
            "HeroFleet",
            "HomeApartment",
            "JourneyDirector",
            "JourneyPlatform",
            "JourneySimulation",
            "LagosMoments",
            "LegacyChapterPlan",
            "MapCorridor",
            "MatchSimulation",
            "MomentArbiter",
            "MomentDirector",
            "MomentPlan",
            "NycMoments",
            "OwnerState",
            "PackChapterPlan",
            "PackResult",
            "PlateArt",
            "PresentationEvents",
            "PurchaseReconciler",
            "RoofCargoKit",
            "RoofMount",
            "RouteMotion",
            "SignWriter",
            "SlotRegistry",
            "SpaceTour",
            "StopKind",
            "StreetLifeSimulation",
            "StreetPhenology",
            "TrafficSimulation",
            "Trial",
            "TrialPolicy",
            "VehicleOptics",
            "WorldProfile"
    ));

    private static final String[] L1_L3_FORBIDDEN = {
        "com/badlogic/",
        "android/",
        "androidx/",
        "org/lwjgl/"
    };

    private static final String[] CORE_FORBIDDEN = {
        "android/",
        "androidx/",
        "com/badlogic/gdx/backends/",
        "org/lwjgl/"
    };

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    public static void main(String[] args) throws IOException {
        Path classesDir = args.length > 0
                ? Paths.get(args[0])
                : Paths.get("build", "classes", "java", "main");
        require(Files.isDirectory(classesDir), "Missing classes directory: " + classesDir.toAbsolutePath());

        // Mandatory built-in negative controls verifying the scanner rejects forbidden bytecode references.
        byte[] badPureJdk = syntheticClassBytes(
                CORE_PACKAGE_PREFIX + "BadPureJdk",
                "java/lang/Object",
                "com/badlogic/gdx/Gdx"
        );
        Set<String> pureControlViolations = findForbiddenReferences(badPureJdk, L1_L3_FORBIDDEN);
        require(!pureControlViolations.isEmpty(), "Negative control failed: scanner missed com/badlogic/gdx/Gdx");

        byte[] badCore = syntheticClassBytes(
                CORE_PACKAGE_PREFIX + "BadCoreClass",
                "java/lang/Object",
                "android/content/Context"
        );
        Set<String> coreControlViolations = findForbiddenReferences(badCore, CORE_FORBIDDEN);
        require(!coreControlViolations.isEmpty(), "Negative control failed: scanner missed android/content/Context");

        List<Path> classFiles = new ArrayList<>();
        try (Stream<Path> walk = Files.walk(classesDir)) {
            walk.filter(p -> Files.isRegularFile(p) && p.getFileName().toString().endsWith(".class"))
                .sorted()
                .forEach(classFiles::add);
        }
        require(!classFiles.isEmpty(), "No .class files found under " + classesDir);

        Set<String> checkedDesignated = new HashSet<>();
        int totalCoreScanned = 0;
        List<String> violations = new ArrayList<>();

        for (Path classFile : classFiles) {
            String rel = classesDir.relativize(classFile).toString().replace('\\', '/');
            byte[] bytes = Files.readAllBytes(classFile);
            totalCoreScanned++;

            Set<String> coreBad = findForbiddenReferences(bytes, CORE_FORBIDDEN);
            if (!coreBad.isEmpty()) {
                violations.add(rel + " violates Core Platform Neutrality: " + coreBad);
            }

            if (rel.startsWith(CORE_PACKAGE_PREFIX)) {
                String simple = rel.substring(CORE_PACKAGE_PREFIX.length(), rel.length() - ".class".length());
                String outer = simple.contains("$") ? simple.substring(0, simple.indexOf('$')) : simple;
                if (DESIGNATED_PURE_JDK.contains(outer)) {
                    checkedDesignated.add(outer);
                    Set<String> pureBad = findForbiddenReferences(bytes, L1_L3_FORBIDDEN);
                    if (!pureBad.isEmpty()) {
                        violations.add(rel + " violates L1-L3 Pure-JDK boundary: " + pureBad);
                    }
                }
            }
        }

        for (String expected : DESIGNATED_PURE_JDK) {
            require(checkedDesignated.contains(expected), "Designated pure-JDK class missing from build: " + expected);
        }
        require(violations.isEmpty(), "G19 Architecture Violations:\n  " + String.join("\n  ", violations));

        System.out.println("PASS ArchitectureVerification (G19): scanned " + totalCoreScanned
                + " core classfiles (" + checkedDesignated.size()
                + " designated L1-L3 outer classes) + 2 negative controls rejected.");
    }

    static Set<String> findForbiddenReferences(byte[] classBytes, String[] forbiddenPrefixes) throws IOException {
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(classBytes));
        int magic = in.readInt();
        if (magic != 0xCAFEBABE) {
            throw new IOException("Invalid classfile magic: 0x" + Integer.toHexString(magic));
        }
        in.readUnsignedShort(); // minor_version
        in.readUnsignedShort(); // major_version

        int cpCount = in.readUnsignedShort();
        String[] utf8s = new String[cpCount];
        List<Integer> classNameIndices = new ArrayList<>();
        List<Integer> descriptorIndices = new ArrayList<>();

        for (int i = 1; i < cpCount; i++) {
            int tag = in.readUnsignedByte();
            switch (tag) {
                case 1: // CONSTANT_Utf8
                    utf8s[i] = in.readUTF();
                    break;
                case 3: // CONSTANT_Integer
                case 4: // CONSTANT_Float
                case 9: // CONSTANT_Fieldref
                case 10: // CONSTANT_Methodref
                case 11: // CONSTANT_InterfaceMethodref
                case 17: // CONSTANT_Dynamic
                case 18: // CONSTANT_InvokeDynamic
                    in.skipBytes(4);
                    break;
                case 5: // CONSTANT_Long
                case 6: // CONSTANT_Double
                    in.skipBytes(8);
                    i++; // occupies two constant pool slots
                    break;
                case 7: // CONSTANT_Class
                    classNameIndices.add(in.readUnsignedShort());
                    break;
                case 8: // CONSTANT_String
                case 19: // CONSTANT_Module
                case 20: // CONSTANT_Package
                    in.skipBytes(2);
                    break;
                case 12: // CONSTANT_NameAndType
                    in.readUnsignedShort(); // name_index
                    descriptorIndices.add(in.readUnsignedShort());
                    break;
                case 15: // CONSTANT_MethodHandle
                    in.skipBytes(3);
                    break;
                case 16: // CONSTANT_MethodType
                    descriptorIndices.add(in.readUnsignedShort());
                    break;
                default:
                    throw new IOException("Unknown constant pool tag " + tag + " at index " + i);
            }
        }

        Set<String> found = new LinkedHashSet<>();
        for (int idx : classNameIndices) {
            if (idx > 0 && idx < cpCount && utf8s[idx] != null) {
                String internalName = stripArrayPrefix(utf8s[idx]);
                for (String prefix : forbiddenPrefixes) {
                    if (internalName.startsWith(prefix)) {
                        found.add(internalName);
                    }
                }
            }
        }
        for (int idx : descriptorIndices) {
            if (idx > 0 && idx < cpCount && utf8s[idx] != null) {
                String desc = utf8s[idx];
                for (String prefix : forbiddenPrefixes) {
                    if (desc.contains("L" + prefix)) {
                        found.add(desc);
                    }
                }
            }
        }
        return found;
    }

    private static String stripArrayPrefix(String internalName) {
        int i = 0;
        while (i < internalName.length() && internalName.charAt(i) == '[') {
            i++;
        }
        if (i < internalName.length() && internalName.charAt(i) == 'L' && internalName.endsWith(";")) {
            return internalName.substring(i + 1, internalName.length() - 1);
        }
        return internalName;
    }

    /** Synthesizes a minimal valid classfile referencing {@code referencedInternalClass}. */
    private static byte[] syntheticClassBytes(String thisClass, String superClass, String referencedInternalClass)
            throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(baos);
        out.writeInt(0xCAFEBABE);
        out.writeShort(0);
        out.writeShort(55); // Java 11 classfile version

        // Constant pool entries 1..7:
        // 1: Utf8 thisClass
        // 2: Class #1
        // 3: Utf8 superClass
        // 4: Class #3
        // 5: Utf8 referencedInternalClass
        // 6: Class #5
        // 7: Utf8 ("L" + referencedInternalClass + ";")
        out.writeShort(8);
        writeUtf8(out, thisClass);
        out.writeByte(7);
        out.writeShort(1);
        writeUtf8(out, superClass);
        out.writeByte(7);
        out.writeShort(3);
        writeUtf8(out, referencedInternalClass);
        out.writeByte(7);
        out.writeShort(5);
        writeUtf8(out, "L" + referencedInternalClass + ";");

        out.writeShort(0x0021); // public super
        out.writeShort(2); // this_class
        out.writeShort(4); // super_class
        out.writeShort(0); // interfaces_count
        out.writeShort(0); // fields_count
        out.writeShort(0); // methods_count
        out.writeShort(0); // attributes_count
        out.flush();
        return baos.toByteArray();
    }

    private static void writeUtf8(DataOutputStream out, String value) throws IOException {
        byte[] utf = value.getBytes(StandardCharsets.UTF_8);
        out.writeByte(1);
        out.writeShort(utf.length);
        out.write(utf);
    }
}
