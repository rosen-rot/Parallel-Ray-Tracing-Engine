package prte.core;

/**
 * Propiedades de superficie.
 *
 * @param color        albedo RGB lineal (componentes &gt;= 0)
 * @param diffuse      coeficiente difuso kd (&gt;= 0)
 * @param specular     coeficiente especular ks (&gt;= 0)
 * @param shininess    exponente de Blinn-Phong (&gt;= 1)
 * @param reflectivity fracción del color que proviene de la reflexión, en [0, 1]
 */
public record Material(Vec3 color, double diffuse, double specular, double shininess, double reflectivity) {

    public Material {
        if (color.x() < 0 || color.y() < 0 || color.z() < 0) {
            throw new IllegalArgumentException("color no puede tener componentes negativas: " + color);
        }
        if (diffuse < 0) {
            throw new IllegalArgumentException("diffuse debe ser >= 0: " + diffuse);
        }
        if (specular < 0) {
            throw new IllegalArgumentException("specular debe ser >= 0: " + specular);
        }
        if (!(shininess >= 1)) {
            throw new IllegalArgumentException("shininess debe ser >= 1: " + shininess);
        }
        if (!(reflectivity >= 0 && reflectivity <= 1)) {
            throw new IllegalArgumentException("reflectivity debe estar en [0, 1]: " + reflectivity);
        }
    }
}
