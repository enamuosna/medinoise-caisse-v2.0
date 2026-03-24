package sn.medinoise.caisse.dao;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import sn.medinoise.caisse.config.DatabaseConfig;
import sn.medinoise.caisse.model.Produit;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class ProduitDAO {

    private static final Logger log = LoggerFactory.getLogger(ProduitDAO.class);

    // Colonnes explicites incluant image_data (BYTEA)
    private static final String SELECT_BASE = """
        SELECT p.id, p.reference, p.designation, p.categorie_id,
               p.prix_vente_ttc, p.prix_achat_ht, p.tva_taux, p.unite_vente,
               p.stock_alerte, p.actif, p.description, p.image_path, p.code_barre,
               p.image_data,
               c.libelle AS cat_libelle,
               f.libelle AS fam_libelle, f.couleur AS fam_couleur, f.icone AS fam_icone,
               COALESCE(s.quantite, 0) AS stock_dispo
        FROM produits p
        LEFT JOIN categories c ON c.id = p.categorie_id
        LEFT JOIN familles f ON f.id = c.famille_id
        LEFT JOIN stocks s ON s.produit_id = p.id AND s.entrepot_id = 1
        """;

    public List<Produit> findActifs() {
        List<Produit> liste = new ArrayList<>();
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(
                 SELECT_BASE + " WHERE p.actif = TRUE ORDER BY f.libelle, p.designation");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) liste.add(mapper(rs));
        } catch (SQLException e) {
            log.error("Erreur findActifs produits: {}", e.getMessage(), e);
        }
        return liste;
    }

    public List<Produit> findTous() {
        List<Produit> liste = new ArrayList<>();
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(
                 SELECT_BASE + " ORDER BY f.libelle, p.designation");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) liste.add(mapper(rs));
        } catch (SQLException e) {
            log.error("Erreur findTous produits: {}", e.getMessage(), e);
        }
        return liste;
    }

    public List<Produit> findByFamille(String familleCode) {
        List<Produit> liste = new ArrayList<>();
        String sql = SELECT_BASE + " WHERE p.actif=TRUE AND f.code=? ORDER BY p.designation";
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, familleCode);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) liste.add(mapper(rs));
            }
        } catch (SQLException e) {
            log.error("Erreur findByFamille: {}", e.getMessage(), e);
        }
        return liste;
    }

    public List<Produit> rechercherParNom(String terme) {
        List<Produit> liste = new ArrayList<>();
        String sql = SELECT_BASE + " WHERE p.actif=TRUE AND LOWER(p.designation) LIKE LOWER(?) ORDER BY p.designation";
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, "%" + terme + "%");
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) liste.add(mapper(rs));
            }
        } catch (SQLException e) {
            log.error("Erreur recherche produit: {}", e.getMessage(), e);
        }
        return liste;
    }

    public Optional<Produit> findByCodeBarre(String code) {
        String sql = SELECT_BASE + " WHERE p.code_barre = ? AND p.actif = TRUE";
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, code);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return Optional.of(mapper(rs));
            }
        } catch (SQLException e) {
            log.error("Erreur findByCodeBarre: {}", e.getMessage(), e);
        }
        return Optional.empty();
    }

    public Optional<Produit> findById(int id) {
        String sql = SELECT_BASE + " WHERE p.id = ?";
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return Optional.of(mapper(rs));
            }
        } catch (SQLException e) {
            log.error("Erreur findById produit: {}", e.getMessage(), e);
        }
        return Optional.empty();
    }

    /**
     * Met à jour uniquement l'image d'un produit (BYTEA)
     */
    public boolean mettreAJourImage(int produitId, byte[] imageData) {
        String sql = "UPDATE produits SET image_data = ? WHERE id = ?";
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            if (imageData != null) {
                ps.setBytes(1, imageData);
            } else {
                ps.setNull(1, Types.BINARY);
            }
            ps.setInt(2, produitId);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            log.error("Erreur maj image produit #{}: {}", produitId, e.getMessage(), e);
            return false;
        }
    }

    /**
     * Sauvegarde ou met à jour un produit
     */
    public int sauvegarder(Produit p) {
        String sql = """
            INSERT INTO produits
              (reference, designation, categorie_id, prix_vente_ttc, prix_achat_ht,
               tva_taux, unite_vente, stock_alerte, actif, description, code_barre, image_data)
            VALUES (?,?,?,?,?,?,?,?,?,?,?,?)
            ON CONFLICT (reference) DO UPDATE SET
              designation=EXCLUDED.designation,
              prix_vente_ttc=EXCLUDED.prix_vente_ttc,
              tva_taux=EXCLUDED.tva_taux,
              actif=EXCLUDED.actif
            RETURNING id
            """;
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, p.getReference());
            ps.setString(2, p.getDesignation());
            ps.setInt(3, p.getCategorieId());
            ps.setBigDecimal(4, p.getPrixVenteTtc());
            ps.setBigDecimal(5, p.getPrixAchatHt());
            ps.setBigDecimal(6, p.getTvaTaux());
            ps.setString(7, p.getUniteVente());
            ps.setInt(8, p.getStockAlerte());
            ps.setBoolean(9, p.isActif());
            ps.setString(10, p.getDescription());
            ps.setString(11, p.getCodeBarre());
            if (p.getImageData() != null) ps.setBytes(12, p.getImageData());
            else ps.setNull(12, Types.BINARY);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return rs.getInt(1);
            }
        } catch (SQLException e) {
            log.error("Erreur sauvegarde produit: {}", e.getMessage(), e);
        }
        return -1;
    }

    private Produit mapper(ResultSet rs) throws SQLException {
        Produit p = new Produit();
        p.setId(rs.getInt("id"));
        p.setReference(rs.getString("reference"));
        p.setDesignation(rs.getString("designation"));
        p.setCategorieId(rs.getInt("categorie_id"));
        p.setCategorieLibelle(rs.getString("cat_libelle"));
        p.setFamilleLibelle(rs.getString("fam_libelle"));
        p.setFamilleCouleur(rs.getString("fam_couleur"));
        p.setFamilleIcone(rs.getString("fam_icone"));
        p.setPrixVenteTtc(rs.getBigDecimal("prix_vente_ttc"));
        p.setPrixAchatHt(rs.getBigDecimal("prix_achat_ht"));
        p.setTvaTaux(rs.getBigDecimal("tva_taux"));
        p.setUniteVente(rs.getString("unite_vente"));
        p.setStockAlerte(rs.getInt("stock_alerte"));
        p.setActif(rs.getBoolean("actif"));
        p.setDescription(rs.getString("description"));
        p.setImagePath(rs.getString("image_path"));
        p.setCodeBarre(rs.getString("code_barre"));
        p.setStockDisponible(rs.getBigDecimal("stock_dispo"));
        // Charger les bytes de l'image
        byte[] imgBytes = rs.getBytes("image_data");
        if (imgBytes != null && imgBytes.length > 0) {
            p.setImageData(imgBytes);
        }
        return p;
    }
}
