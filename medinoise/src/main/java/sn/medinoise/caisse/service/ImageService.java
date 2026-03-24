package sn.medinoise.caisse.service;

import javafx.scene.image.Image;
import javafx.scene.paint.Color;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import sn.medinoise.caisse.config.DatabaseConfig;
import sn.medinoise.caisse.model.Produit;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.sql.*;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Service de gestion des images produits.
 * - Stockage en BYTEA dans PostgreSQL
 * - Cache en mémoire (ConcurrentHashMap)
 * - Génération d'images placeholder si pas d'image en base
 */
public class ImageService {

    private static final Logger log = LoggerFactory.getLogger(ImageService.class);
    private static final ImageService INSTANCE = new ImageService();

    // Cache images JavaFX : clé = produit_id
    private final Map<Integer, Image> cache = new ConcurrentHashMap<>();

    // Image par défaut si pas de données
    private static final int IMG_SIZE = 160;

    private ImageService() {}

    public static ImageService getInstance() { return INSTANCE; }

    /**
     * Retourne l'image JavaFX pour un produit.
     * 1) Cache mémoire
     * 2) byte[] déjà chargé dans le Produit
     * 3) Placeholder généré
     */
    public Image getImage(Produit produit) {
        if (produit == null) return getPlaceholder("#C8522A");

        // 1. Cache
        if (cache.containsKey(produit.getId())) {
            return cache.get(produit.getId());
        }

        // 2. Depuis les bytes du produit (chargés par ProduitDAO)
        if (produit.getImageData() != null && produit.getImageData().length > 0) {
            try {
                Image img = new Image(new ByteArrayInputStream(produit.getImageData()),
                                     IMG_SIZE, IMG_SIZE, true, true);
                cache.put(produit.getId(), img);
                return img;
            } catch (Exception e) {
                log.warn("Erreur décodage image produit #{}: {}", produit.getId(), e.getMessage());
            }
        }

        // 3. Placeholder
        Image placeholder = getPlaceholder(produit.getFamilleCouleur());
        cache.put(produit.getId(), placeholder);
        return placeholder;
    }

    /**
     * Charge une image depuis un InputStream (upload fichier).
     * Sauvegarde en base et vide le cache pour ce produit.
     */
    public boolean sauvegarderImage(int produitId, InputStream is) {
        String sql = "UPDATE produits SET image_data = ? WHERE id = ?";
        try {
            byte[] bytes = is.readAllBytes();
            try (Connection conn = DatabaseConfig.getConnection();
                 PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setBytes(1, bytes);
                ps.setInt(2, produitId);
                int updated = ps.executeUpdate();
                if (updated > 0) {
                    cache.remove(produitId); // invalider cache
                    log.info("Image produit #{} sauvegardée ({} octets)", produitId, bytes.length);
                    return true;
                }
            }
        } catch (Exception e) {
            log.error("Erreur sauvegarde image produit #{}: {}", produitId, e.getMessage(), e);
        }
        return false;
    }

    /**
     * Génère une image placeholder colorée (SVG-like via canvas JavaFX).
     */
    public Image getPlaceholder(String couleurHex) {
        // On utilise une image de ressource embarquée ou on génère via WritableImage
        String couleur = (couleurHex != null && !couleurHex.isBlank()) ? couleurHex : "#C8522A";
        try {
            // Générer via WritableImage
            javafx.scene.image.WritableImage wi = new javafx.scene.image.WritableImage(IMG_SIZE, IMG_SIZE);
            javafx.scene.image.PixelWriter pw = wi.getPixelWriter();
            Color bg  = Color.web("#FDF6EC");
            Color col = Color.web(couleur);
            Color border = col.darker();

            // Fond crème
            for (int y = 0; y < IMG_SIZE; y++)
                for (int x = 0; x < IMG_SIZE; x++)
                    pw.setColor(x, y, bg);

            // Rectangle coloré arrondi simulé (zone centrale)
            int pad = 10, r = 18;
            for (int y = pad; y < IMG_SIZE - pad; y++) {
                for (int x = pad; x < IMG_SIZE - pad; x++) {
                    // Bordure arrondie (distance au coin)
                    int dx = Math.max(0, Math.max(pad + r - x, x - (IMG_SIZE - pad - r)));
                    int dy = Math.max(0, Math.max(pad + r - y, y - (IMG_SIZE - pad - r)));
                    double dist = Math.sqrt(dx * dx + dy * dy);
                    if (dist <= r) {
                        // Gradient vertical léger
                        double t = (double)(y - pad) / (IMG_SIZE - 2 * pad);
                        Color c = col.interpolate(col.darker(), t * 0.3);
                        pw.setColor(x, y, c);
                    }
                }
            }
            return wi;
        } catch (Exception e) {
            // Fallback : image unie
            javafx.scene.image.WritableImage wi = new javafx.scene.image.WritableImage(IMG_SIZE, IMG_SIZE);
            return wi;
        }
    }

    /** Vide tout le cache (après mise à jour globale) */
    public void viderCache() {
        cache.clear();
    }

    /** Vide le cache pour un produit spécifique */
    public void viderCache(int produitId) {
        cache.remove(produitId);
    }
}
