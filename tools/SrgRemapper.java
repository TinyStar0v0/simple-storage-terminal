import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.jar.*;
import java.util.zip.*;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.Remapper;

/**
 * Offline notch -> SRG remapper for 1.7.10 Minecraft / Forge jars.
 * Unlike ForgeAutoRenamingTool it does not need the full class hierarchy.
 */
public final class SrgRemapper {

    static final class Key {
        final String owner, name, desc;
        Key(String owner, String name, String desc) {
            this.owner = owner;
            this.name = name;
            this.desc = desc;
        }
        @Override public int hashCode() { return (owner.hashCode() * 31 + name.hashCode()) * 31 + desc.hashCode(); }
        @Override public boolean equals(Object o) {
            if (!(o instanceof Key)) return false;
            Key k = (Key) o;
            return owner.equals(k.owner) && name.equals(k.name) && desc.equals(k.desc);
        }
    }

    static final Map<String, String> classes = new HashMap<>();
    static final Map<Key, String> methods = new HashMap<>();
    static final Map<Key, String> fields = new HashMap<>();
    static final Map<String, String> methodBySig = new HashMap<>();
    static final Map<String, String> fieldByName = new HashMap<>();

    public static void main(String[] args) throws Exception {
        if (args.length != 3) {
            System.err.println("usage: SrgRemapper <input.jar> <mapping.srg> <output.jar>");
            System.exit(1);
        }
        load(Paths.get(args[1]));
        try (JarInputStream in = new JarInputStream(new FileInputStream(args[0]));
             JarOutputStream out = new JarOutputStream(new FileOutputStream(args[2]))) {
            JarEntry entry;
            byte[] buf = new byte[8192];
            while ((entry = in.getNextJarEntry()) != null) {
                String name = entry.getName();
                if (name.equalsIgnoreCase("META-INF/MANIFEST.MF")) {
                    ByteArrayOutputStream bos = new ByteArrayOutputStream();
                    int n;
                    while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
                    String manifest = new String(bos.toByteArray(), "UTF-8");
                    StringBuilder sb = new StringBuilder();
                    for (String line : manifest.split("\\r?\\n")) {
                        String lower = line.toLowerCase(Locale.ROOT);
                        if (lower.startsWith("signature-version:") || lower.startsWith("digest-algorithms:")) continue;
                        sb.append(line).append("\r\n");
                    }
                    byte[] m = sb.toString().getBytes("UTF-8");
                    out.putNextEntry(new JarEntry(name));
                    out.write(m);
                    out.closeEntry();
                    continue;
                }
                if (name.endsWith(".class")) {
                    ByteArrayOutputStream bos = new ByteArrayOutputStream();
                    int n;
                    while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
                    byte[] data = bos.toByteArray();
                    String internalName = new ClassReader(data).getClassName();
                    String mappedName = classes.getOrDefault(internalName, internalName);
                    out.putNextEntry(new JarEntry(mappedName + ".class"));
                    out.write(remapClass(data));
                    out.closeEntry();
                } else {
                    out.putNextEntry(new JarEntry(name));
                    int n;
                    while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                    out.closeEntry();
                }
            }
        }
        System.out.println("done: " + args[2] + " (classes=" + classes.size() + ", methods=" + methods.size() + ", fields=" + fields.size() + ")");
    }

    static void load(Path path) throws IOException {
        for (String line : Files.readAllLines(path)) {
            if (line.startsWith("CL: ")) {
                String[] p = line.substring(4).split(" ");
                if (p.length >= 2) classes.put(p[0], p[1]);
            } else if (line.startsWith("MD: ")) {
                String[] p = line.substring(4).split(" ");
                if (p.length >= 3) {
                    int slash = p[0].lastIndexOf('/');
                    if (slash < 0) continue;
                    String owner = p[0].substring(0, slash);
                    String name = p[0].substring(slash + 1);
                    int targetSlash = p[2].lastIndexOf('/');
                    String target = targetSlash < 0 ? p[2] : p[2].substring(targetSlash + 1);
                    methods.put(new Key(owner, name, p[1]), target);
                    methodBySig.put(name + p[1], target);
                }
            } else if (line.startsWith("FD: ")) {
                String[] p = line.substring(4).split(" ");
                if (p.length >= 2) {
                    int slash = p[0].lastIndexOf('/');
                    if (slash < 0) continue;
                    String owner = p[0].substring(0, slash);
                    String name = p[0].substring(slash + 1);
                    int targetSlash = p[1].lastIndexOf('/');
                    String target = targetSlash < 0 ? p[1] : p[1].substring(targetSlash + 1);
                    fields.put(new Key(owner, name, ""), target);
                    fieldByName.put(name, target);
                }
            }
        }
    }

    static byte[] remapClass(byte[] data) {
        ClassReader reader = new ClassReader(data);
        ClassWriter writer = new ClassWriter(0);
        reader.accept(new ClassRemapper(writer, new Remapper() {
            @Override public String map(String internalName) {
                String mapped = classes.get(internalName);
                return mapped != null ? mapped : internalName;
            }
            @Override public String mapMethodName(String owner, String name, String descriptor) {
                String mapped = methods.get(new Key(owner, name, descriptor));
                if (mapped != null) return mapped;
                if (classes.containsKey(owner)) {
                    String bySig = methodBySig.get(name + descriptor);
                    if (bySig != null) return bySig;
                }
                return name;
            }
            @Override public String mapFieldName(String owner, String name, String descriptor) {
                String mapped = fields.get(new Key(owner, name, ""));
                if (mapped != null) return mapped;
                if (classes.containsKey(owner)) {
                    String byName = fieldByName.get(name);
                    if (byName != null) return byName;
                }
                return name;
            }
        }), 0);
        return writer.toByteArray();
    }
}
