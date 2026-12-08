import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.Set;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;

public final class PatchVexon {

    private static final String OWNER = "com/vexon/util/render/HeadlessFontMetrics";
    private static final long FIXED_TIME = 1704067200000L; // 2024-01-01T00:00:00Z

    public static void main(String[] args) throws Exception {
        if (args.length != 2) {
            System.err.println("usage: PatchVexon <input.jar> <output.jar>");
            System.exit(2);
        }

        Path input = Path.of(args[0]);
        Path output = Path.of(args[1]);

        try (JarFile jar = new JarFile(input.toFile())) {
            Manifest manifest = jar.getManifest();
            if (manifest == null) {
                manifest = new Manifest();
            }
            manifest.getMainAttributes().putValue("Vexon-Mobile-Fix", "headless-awt-font");

            Set<String> written = new HashSet<>();
            try (JarOutputStream out = new JarOutputStream(Files.newOutputStream(output))) {
                JarEntry manifestEntry = new JarEntry("META-INF/MANIFEST.MF");
                manifestEntry.setTime(FIXED_TIME);
                out.putNextEntry(manifestEntry);
                manifest.write(out);
                out.closeEntry();
                written.add("META-INF/MANIFEST.MF");

                Enumeration<JarEntry> entries = jar.entries();
                while (entries.hasMoreElements()) {
                    JarEntry entry = entries.nextElement();
                    String name = entry.getName();
                    if ("META-INF/MANIFEST.MF".equalsIgnoreCase(name) || written.contains(name)) {
                        continue;
                    }
                    byte[] data = readAll(jar.getInputStream(entry));
                    if ("com/vexon/util/render/CustomFontRenderer.class".equals(name)) {
                        data = patchCustomFontRenderer(data);
                        System.out.println("patched " + name);
                    }
                    writeEntry(out, name, data, FIXED_TIME);
                    written.add(name);
                }

                String helper = "com/vexon/util/render/HeadlessFontMetrics.class";
                if (!written.contains(helper)) {
                    byte[] data = readAll(PatchVexon.class.getResourceAsStream("/" + helper));
                    writeEntry(out, helper, data, FIXED_TIME);
                    System.out.println("added " + helper);
                }
            }
        }
    }

    private static byte[] patchCustomFontRenderer(byte[] bytes) {
        ClassReader reader = new ClassReader(bytes);
        ClassNode node = new ClassNode();
        reader.accept(node, 0);

        for (MethodNode method : node.methods) {
            if ("drawString".equals(method.name)) {
                patchDrawString(method);
            }
            for (AbstractInsnNode insn : method.instructions) {
                if (!(insn instanceof MethodInsnNode)) {
                    continue;
                }
                MethodInsnNode call = (MethodInsnNode) insn;
                if ("loadGlyph".equals(method.name)) {
                    if ("java/awt/Font".equals(call.owner)
                            && "getStringBounds".equals(call.name)
                            && "(Ljava/lang/String;Ljava/awt/font/FontRenderContext;)Ljava/awt/geom/Rectangle2D;".equals(call.desc)) {
                        call.setOpcode(Opcodes.INVOKESTATIC);
                        call.owner = OWNER;
                        call.name = "getStringBounds";
                        call.desc = "(Ljava/awt/Font;Ljava/lang/String;Ljava/awt/font/FontRenderContext;)Ljava/awt/geom/Rectangle2D;";
                        call.itf = false;
                    } else if ("java/awt/Graphics2D".equals(call.owner)
                            && "drawString".equals(call.name)
                            && "(Ljava/lang/String;II)V".equals(call.desc)) {
                        call.setOpcode(Opcodes.INVOKESTATIC);
                        call.owner = OWNER;
                        call.name = "drawString";
                        call.desc = "(Ljava/awt/Graphics2D;Ljava/lang/String;II)V";
                        call.itf = false;
                    }
                } else if ("getWidth".equals(method.name)
                        && "java/awt/Graphics2D".equals(call.owner)
                        && "getFontMetrics".equals(call.name)
                        && "()Ljava/awt/FontMetrics;".equals(call.desc)) {
                    call.setOpcode(Opcodes.INVOKESTATIC);
                    call.owner = OWNER;
                    call.name = "getFontMetrics";
                    call.desc = "(Ljava/awt/Graphics2D;)Ljava/awt/FontMetrics;";
                    call.itf = false;
                }
            }
        }

        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return writer.toByteArray();
    }

    /**
     * Replaces the glyph-cache lookup with a failure-tolerant helper and sends
     * a missing glyph to Minecraft's own text renderer instead of returning
     * silently.
     */
    private static void patchDrawString(MethodNode method) {
        MethodInsnNode textureLookup = null;
        for (AbstractInsnNode insn : method.instructions) {
            if (insn instanceof MethodInsnNode) {
                MethodInsnNode call = (MethodInsnNode) insn;
                if ("java/util/LinkedHashMap".equals(call.owner)
                        && "computeIfAbsent".equals(call.name)
                        && "(Ljava/lang/Object;Ljava/util/function/Function;)Ljava/lang/Object;".equals(call.desc)) {
                    call.setOpcode(Opcodes.INVOKESTATIC);
                    call.owner = OWNER;
                    call.name = "computeIfAbsent";
                    call.desc = "(Ljava/util/Map;Ljava/lang/String;Ljava/util/function/Function;)Ljava/lang/Object;";
                    call.itf = false;
                }
                if ("net/minecraft/class_1043".equals(call.owner)
                        && "method_71659".equals(call.name)
                        && textureLookup == null) {
                    textureLookup = call;
                }
            }
        }

        if (textureLookup == null) {
            throw new IllegalStateException("texture lookup not found");
        }

        AbstractInsnNode cursor = textureLookup;
        while (cursor != null && !(cursor instanceof InsnNode && cursor.getOpcode() == Opcodes.RETURN)) {
            cursor = cursor.getNext();
        }
        if (cursor == null) {
            throw new IllegalStateException("null-glyph return not found");
        }

        InsnList fallback = new InsnList();
        fallback.add(new VarInsnNode(Opcodes.ALOAD, 1));
        fallback.add(new VarInsnNode(Opcodes.ALOAD, 2));
        fallback.add(new VarInsnNode(Opcodes.FLOAD, 3));
        fallback.add(new VarInsnNode(Opcodes.FLOAD, 4));
        fallback.add(new VarInsnNode(Opcodes.ILOAD, 5));
        fallback.add(new MethodInsnNode(Opcodes.INVOKESTATIC, OWNER, "drawFallback",
                "(Ljava/lang/Object;Ljava/lang/String;FFI)V", false));
        method.instructions.insertBefore(cursor, fallback);
    }

    private static void writeEntry(JarOutputStream out, String name, byte[] data, long time) throws Exception {
        JarEntry entry = new JarEntry(name);
        if (time > 0) {
            entry.setTime(time);
        }
        out.putNextEntry(entry);
        out.write(data);
        out.closeEntry();
    }

    private static byte[] readAll(InputStream in) throws Exception {
        if (in == null) {
            throw new IllegalStateException("missing resource");
        }
        try (InputStream stream = in; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = stream.read(buffer)) != -1) {
                out.write(buffer, 0, read);
            }
            return out.toByteArray();
        }
    }
}
