package sn.medinoise.caisse.controller;

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.*;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import sn.medinoise.caisse.dao.ProduitDAO;
import sn.medinoise.caisse.model.Produit;
import sn.medinoise.caisse.service.ImageService;
import sn.medinoise.caisse.util.FormatUtil;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.ResourceBundle;

public class GestionProduitsController implements Initializable {

    private static final Logger log = LoggerFactory.getLogger(GestionProduitsController.class);
    private static final long MAX_SIZE_BYTES = 2 * 1024 * 1024; // 2 MB

    @FXML private TextField tfFiltrer;
    @FXML private ListView<Produit> lvProduits;
    @FXML private VBox zoneEdition, zoneVide;
    @FXML private Label lblRefProduit, lblNomProduit, lblPrixProduit;
    @FXML private ImageView ivPreview;
    @FXML private Label lblAucuneImage;
    @FXML private Label lblStatutUpload;

    private final ProduitDAO  produitDAO   = new ProduitDAO();
    private final ImageService imageService = ImageService.getInstance();

    private List<Produit> tousLesProduits = new ArrayList<>();
    private Produit        produitSelectionne;

    @Override
    public void initialize(URL url, ResourceBundle rb) {
        configurerListView();
        chargerProduits();
    }

    // ─────────────────────────────────────────────────────────────
    //  ListView avec rendu personnalisé (image + nom + prix)
    // ─────────────────────────────────────────────────────────────
    private void configurerListView() {
        lvProduits.setCellFactory(lv -> new ListCell<>() {
            private final ImageView    iv     = new ImageView();
            private final Label        lblNom = new Label();
            private final Label        lblPx  = new Label();
            private final Label        lblRef = new Label();
            private final VBox         textes = new VBox(2, lblNom, lblRef);
            private final HBox         hbox   = new HBox(10, iv, textes);
            private final Label        imgBadge = new Label();
            private final Region       spacer   = new Region();
            {
                iv.setFitWidth(48);
                iv.setFitHeight(48);
                iv.setPreserveRatio(true);
                iv.setSmooth(true);
                javafx.scene.shape.Rectangle clip = new javafx.scene.shape.Rectangle(48, 48);
                clip.setArcWidth(8); clip.setArcHeight(8);
                iv.setClip(clip);
                lblNom.setStyle("-fx-font-size:13px; -fx-font-weight:bold; -fx-text-fill:#3D2010;");
                lblNom.setWrapText(true);
                lblRef.setStyle("-fx-font-size:10px; -fx-text-fill:#7A6255;");
                lblPx.setStyle("-fx-font-size:12px; -fx-font-weight:bold; -fx-text-fill:#C8522A;");
                imgBadge.setStyle("-fx-background-radius:10; -fx-padding:2 8; -fx-font-size:10px; -fx-font-weight:bold;");
                textes.setAlignment(Pos.CENTER_LEFT);
                HBox.setHgrow(textes, Priority.ALWAYS);
                HBox.setHgrow(spacer, Priority.ALWAYS);
                hbox.setAlignment(Pos.CENTER_LEFT);
                hbox.setPadding(new Insets(6, 10, 6, 8));
                setOnMouseClicked(e -> {
                    if (getItem() != null) selectionnerProduit(getItem());
                });
            }
            @Override protected void updateItem(Produit p, boolean empty) {
                super.updateItem(p, empty);
                if (empty || p == null) { setGraphic(null); return; }
                iv.setImage(imageService.getImage(p));
                lblNom.setText(p.getDesignation());
                lblRef.setText(p.getReference() + " · " + p.getCategorieLibelle());
                lblPx.setText(FormatUtil.fcfa(p.getPrixVenteTtc()));
                if (p.getImageData() != null && p.getImageData().length > 0) {
                    imgBadge.setText("✓ Image");
                    imgBadge.setStyle("-fx-background-color:#E8F5E9; -fx-text-fill:#2E7D32;"
                                     + " -fx-background-radius:10; -fx-padding:2 8;"
                                     + " -fx-font-size:10px; -fx-font-weight:bold;");
                } else {
                    imgBadge.setText("Pas d'image");
                    imgBadge.setStyle("-fx-background-color:#FFF8E7; -fx-text-fill:#E65100;"
                                     + " -fx-background-radius:10; -fx-padding:2 8;"
                                     + " -fx-font-size:10px; -fx-font-weight:bold;");
                }
                VBox info = new VBox(4, textes, new HBox(spacer, imgBadge, lblPx));
                HBox cell = new HBox(10, iv, info);
                cell.setAlignment(Pos.CENTER_LEFT);
                cell.setPadding(new Insets(6, 10, 6, 8));
                HBox.setHgrow(info, Priority.ALWAYS);
                setGraphic(cell);
            }
        });
    }

    // ─────────────────────────────────────────────────────────────
    //  Chargement & filtrage
    // ─────────────────────────────────────────────────────────────
    private void chargerProduits() {
        tousLesProduits = produitDAO.findTous();
        afficherListe(tousLesProduits);
    }

    private void afficherListe(List<Produit> produits) {
        ObservableList<Produit> obs = FXCollections.observableArrayList(produits);
        lvProduits.setItems(obs);
    }

    @FXML private void onFiltrer() {
        String terme = tfFiltrer.getText().trim().toLowerCase();
        if (terme.isEmpty()) {
            afficherListe(tousLesProduits);
        } else {
            List<Produit> filtres = tousLesProduits.stream()
                .filter(p -> p.getDesignation().toLowerCase().contains(terme)
                          || p.getReference().toLowerCase().contains(terme))
                .toList();
            afficherListe(filtres);
        }
    }

    @FXML private void onRecharger() {
        imageService.viderCache();
        chargerProduits();
        if (produitSelectionne != null) {
            produitDAO.findById(produitSelectionne.getId())
                .ifPresent(this::selectionnerProduit);
        }
        afficherStatut("✓ Produits rechargés depuis la base de données", true);
    }

    // ─────────────────────────────────────────────────────────────
    //  Sélection d'un produit
    // ─────────────────────────────────────────────────────────────
    private void selectionnerProduit(Produit p) {
        produitSelectionne = p;
        lblRefProduit.setText(p.getReference() + " · " + p.getFamilleLibelle());
        lblNomProduit.setText(p.getDesignation());
        lblPrixProduit.setText(FormatUtil.fcfa(p.getPrixVenteTtc()));

        actualiserPreview(p);
        zoneEdition.setVisible(true);
        zoneEdition.setManaged(true);
        zoneVide.setVisible(false);
        zoneVide.setManaged(false);
        lblStatutUpload.setText("");
    }

    private void actualiserPreview(Produit p) {
        boolean hasImage = p.getImageData() != null && p.getImageData().length > 0;
        if (hasImage) {
            try {
                Image img = new Image(new ByteArrayInputStream(p.getImageData()),
                                      200, 200, true, true);
                ivPreview.setImage(img);
                lblAucuneImage.setVisible(false);
            } catch (Exception e) {
                ivPreview.setImage(imageService.getPlaceholder(p.getFamilleCouleur()));
                lblAucuneImage.setVisible(false);
            }
        } else {
            ivPreview.setImage(imageService.getPlaceholder(p.getFamilleCouleur()));
            lblAucuneImage.setVisible(true);
        }
    }

    // ─────────────────────────────────────────────────────────────
    //  Upload image depuis fichier
    // ─────────────────────────────────────────────────────────────
    @FXML private void onChoisirImage() {
        if (produitSelectionne == null) return;
        FileChooser fc = new FileChooser();
        fc.setTitle("Choisir l'image — " + produitSelectionne.getDesignation());
        fc.getExtensionFilters().addAll(
            new FileChooser.ExtensionFilter("Images", "*.png", "*.jpg", "*.jpeg", "*.gif", "*.bmp"),
            new FileChooser.ExtensionFilter("PNG",  "*.png"),
            new FileChooser.ExtensionFilter("JPEG", "*.jpg", "*.jpeg"),
            new FileChooser.ExtensionFilter("Tous", "*.*")
        );
        File file = fc.showOpenDialog(ivPreview.getScene().getWindow());
        if (file == null) return;

        // Vérification taille
        if (file.length() > MAX_SIZE_BYTES) {
            afficherStatut("❌ Fichier trop volumineux (max 2 MB). Taille: "
                + file.length() / 1024 + " KB", false);
            return;
        }

        try (FileInputStream fis = new FileInputStream(file)) {
            byte[] bytes = fis.readAllBytes();

            // Sauvegarder en base
            boolean ok = produitDAO.mettreAJourImage(produitSelectionne.getId(), bytes);
            if (ok) {
                produitSelectionne.setImageData(bytes);
                imageService.viderCache(produitSelectionne.getId());
                actualiserPreview(produitSelectionne);
                // Rafraîchir la liste
                lvProduits.refresh();
                afficherStatut("✅ Image sauvegardée pour « "
                    + produitSelectionne.getDesignation() + " » (" + bytes.length / 1024 + " KB)", true);
                log.info("Image produit {} mise à jour ({} octets)",
                    produitSelectionne.getReference(), bytes.length);
            } else {
                afficherStatut("❌ Erreur lors de la sauvegarde en base de données.", false);
            }
        } catch (Exception e) {
            afficherStatut("❌ Erreur lecture fichier: " + e.getMessage(), false);
            log.error("Erreur upload image: {}", e.getMessage(), e);
        }
    }

    @FXML private void onImageDefaut() {
        if (produitSelectionne == null) return;
        // Charger depuis les resources embarquées
        String ref = produitSelectionne.getReference();
        try (var is = getClass().getResourceAsStream(
                "/sn/medinoise/caisse/images/" + ref + ".png")) {
            if (is != null) {
                byte[] bytes = is.readAllBytes();
                boolean ok = produitDAO.mettreAJourImage(produitSelectionne.getId(), bytes);
                if (ok) {
                    produitSelectionne.setImageData(bytes);
                    imageService.viderCache(produitSelectionne.getId());
                    actualiserPreview(produitSelectionne);
                    lvProduits.refresh();
                    afficherStatut("✅ Image par défaut appliquée pour « "
                        + produitSelectionne.getDesignation() + " »", true);
                }
            } else {
                afficherStatut("⚠ Pas d'image par défaut pour " + ref, false);
            }
        } catch (Exception e) {
            afficherStatut("❌ Erreur: " + e.getMessage(), false);
        }
    }

    @FXML private void onSupprimerImage() {
        if (produitSelectionne == null) return;
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
        alert.setTitle("Supprimer l'image");
        alert.setHeaderText("Supprimer l'image de « " + produitSelectionne.getDesignation() + " » ?");
        alert.setContentText("L'image sera effacée de la base de données.");
        alert.showAndWait().ifPresent(r -> {
            if (r == ButtonType.OK) {
                boolean ok = produitDAO.mettreAJourImage(produitSelectionne.getId(), null);
                if (ok) {
                    produitSelectionne.setImageData(null);
                    imageService.viderCache(produitSelectionne.getId());
                    actualiserPreview(produitSelectionne);
                    lvProduits.refresh();
                    afficherStatut("✓ Image supprimée", true);
                }
            }
        });
    }

    @FXML private void onFermer() {
        ((Stage) lvProduits.getScene().getWindow()).close();
    }

    // ─────────────────────────────────────────────────────────────
    //  Affichage statut
    // ─────────────────────────────────────────────────────────────
    private void afficherStatut(String msg, boolean succes) {
        lblStatutUpload.setText(msg);
        lblStatutUpload.setStyle("-fx-font-size:13px; -fx-font-weight:bold; -fx-padding:8 16;"
            + " -fx-background-radius:8;"
            + (succes ? " -fx-background-color:#E8F5E9; -fx-text-fill:#2E7D32;"
                      : " -fx-background-color:#FFEBEE; -fx-text-fill:#C62828;"));
    }
}
