package prte.io;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import prte.core.Camera;
import prte.core.Light;
import prte.core.Material;
import prte.core.Scene;
import prte.core.Sphere;
import prte.core.Vec3;

/**
 * Lector del formato {@code .scene}: texto plano, una directiva por línea, argumentos posicionales
 * separados por espacios. {@code #} inicia un comentario.
 *
 * <pre>
 * camera     fx fy fz  ax ay az  ux uy uz  fov      (obligatoria, una vez)
 * background r g b                                 (opcional, una vez; defecto 0 0 0)
 * ambient    r g b                                 (opcional, una vez; defecto 0 0 0)
 * material   nombre  r g b  kd  ks  shininess  reflectivity
 * sphere     cx cy cz  radio  nombre_material      (material definido antes)
 * light      x y z  r g b
 * </pre>
 *
 * Cualquier error se informa como {@link SceneFormatException} con el número de línea.
 */
public final class SceneLoader {

    /** Error de formato en un archivo de escena. */
    public static final class SceneFormatException extends RuntimeException {
        private static final long serialVersionUID = 1L;

        SceneFormatException(String message) {
            super(message);
        }
    }

    private SceneLoader() {
    }

    public static Scene load(Path path) throws IOException {
        return parse(Files.readString(path, StandardCharsets.UTF_8), path.toString());
    }

    /**
     * @param source nombre usado en los mensajes de error
     */
    public static Scene parse(String text, String source) {
        Camera camera = null;
        Vec3 background = null;
        Vec3 ambient = null;
        Map<String, Material> materials = new HashMap<>();
        List<Sphere> spheres = new ArrayList<>();
        List<Light> lights = new ArrayList<>();

        String[] lines = text.split("\\R", -1);
        for (int i = 0; i < lines.length; i++) {
            int lineNo = i + 1;
            String line = lines[i];
            int hash = line.indexOf('#');
            if (hash >= 0) {
                line = line.substring(0, hash);
            }
            line = line.strip();
            if (line.isEmpty()) {
                continue;
            }
            String[] tok = line.split("\\s+");
            Line l = new Line(source, lineNo, tok);
            try {
                switch (tok[0]) {
                    case "camera" -> {
                        l.expect(11, "camera fx fy fz ax ay az ux uy uz fov");
                        if (camera != null) {
                            throw l.error("'camera' duplicada");
                        }
                        camera = new Camera(l.vec(1), l.vec(4), l.vec(7), l.num(10));
                    }
                    case "background" -> {
                        l.expect(4, "background r g b");
                        if (background != null) {
                            throw l.error("'background' duplicado");
                        }
                        background = l.nonNegativeVec(1);
                    }
                    case "ambient" -> {
                        l.expect(4, "ambient r g b");
                        if (ambient != null) {
                            throw l.error("'ambient' duplicado");
                        }
                        ambient = l.nonNegativeVec(1);
                    }
                    case "material" -> {
                        l.expect(9, "material nombre r g b kd ks shininess reflectivity");
                        String name = tok[1];
                        if (materials.containsKey(name)) {
                            throw l.error("material '" + name + "' duplicado");
                        }
                        materials.put(name, new Material(l.vec(2), l.num(5), l.num(6), l.num(7), l.num(8)));
                    }
                    case "sphere" -> {
                        l.expect(6, "sphere cx cy cz radio material");
                        Material m = materials.get(tok[5]);
                        if (m == null) {
                            throw l.error("material '" + tok[5] + "' no definido (debe declararse antes)");
                        }
                        spheres.add(new Sphere(l.vec(1), l.num(4), m));
                    }
                    case "light" -> {
                        l.expect(7, "light x y z r g b");
                        lights.add(new Light(l.vec(1), l.vec(4)));
                    }
                    default -> throw l.error("directiva desconocida '" + tok[0] + "'");
                }
            } catch (IllegalArgumentException e) {
                throw l.error(e.getMessage());
            }
        }

        if (camera == null) {
            throw new SceneFormatException(source + ": falta la directiva 'camera'");
        }
        return new Scene(camera, spheres, lights,
                background != null ? background : Vec3.ZERO,
                ambient != null ? ambient : Vec3.ZERO);
    }

    /** Acceso a los tokens de una línea con mensajes de error localizados. */
    private record Line(String source, int lineNo, String[] tok) {

        void expect(int count, String usage) {
            if (tok.length != count) {
                throw error("se esperaban " + (count - 1) + " argumentos: " + usage);
            }
        }

        double num(int i) {
            try {
                double d = Double.parseDouble(tok[i]);
                if (!Double.isFinite(d)) {
                    throw error("numero no finito '" + tok[i] + "'");
                }
                return d;
            } catch (NumberFormatException e) {
                throw error("numero invalido '" + tok[i] + "'");
            }
        }

        Vec3 vec(int i) {
            return new Vec3(num(i), num(i + 1), num(i + 2));
        }

        Vec3 nonNegativeVec(int i) {
            Vec3 v = vec(i);
            if (v.x() < 0 || v.y() < 0 || v.z() < 0) {
                throw error("las componentes de color no pueden ser negativas");
            }
            return v;
        }

        SceneFormatException error(String msg) {
            return new SceneFormatException(source + ":" + lineNo + ": " + msg);
        }
    }
}
