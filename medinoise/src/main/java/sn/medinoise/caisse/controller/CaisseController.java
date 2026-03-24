package sn.medinoise.caisse.controller;

import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.fxml.Initializable;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.*;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.util.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import sn.medinoise.caisse.dao.CaisseDAO;
import sn.medinoise.caisse.dao.ProduitDAO;
import sn.medinoise.caisse.dao.VenteDAO;
import sn.medinoise.caisse.model.LigneTicket;
import sn.medinoise.caisse.model.Produit;
import sn.medinoise.caisse.model.Vente;
import sn.medinoise.caisse.service.ImageService;
import sn.medinoise.caisse.service.TicketService;
import sn.medinoise.caisse.session.SessionManager;
import sn.medinoise.caisse.util.FormatUtil;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.URL;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

public class CaisseController implements Initializable {

    private static final Logger log = LoggerFactory.getLogger(CaisseController.class);

    // ── Topbar
    @FXML private Label lblCaisse, lblHeure, lblUser, lblRole;
    @FXML private Label lblNbVentes, lblCaTotale, lblNbProduits, lblStatutDB;

    // ── Produits
    @FXML private TextField tfRecherche, tfCodeBarre;
    @FXML private HBox hbxCategories;
    @FXML private FlowPane fpProduits;

    // ── Ticket
    @FXML private Label lblNumTicket, lblNbArticles;
    @FXML private TextField tfClientNom, tfClientTel;
    @FXML private TableView<LigneTicket> tvTicket;
    @FXML private TableColumn<LigneTicket, String>     colProduit;
    @FXML private TableColumn<LigneTicket, BigDecimal> colQte, colPrix, colMontant;
    @FXML private TableColumn<LigneTicket, Void>       colAction;
    @FXML private Label lblMontantHt, lblMontantTva, lblTotalTtc, lblRemise;
    @FXML private HBox hbxRemise;
    @FXML private Button btnPayer;

    // ✅ StackPane injecté depuis le FXML pour les toasts
    @FXML private StackPane rootStack;

    // ── DAO & Services
    private final ProduitDAO    produitDAO    = new ProduitDAO();
    private final VenteDAO      venteDAO      = new VenteDAO();
    private final CaisseDAO     caisseDAO     = new CaisseDAO();
    private final TicketService ticketService = new TicketService();
    private final ImageService  imageService  = ImageService.getInstance();
    private final SessionManager sm           = SessionManager.getInstance();

    // ── État courant
    private Vente         venteEnCours    = new Vente();
    private List<Produit> tousLesProduits = new ArrayList<>();
    private String        familleSelectee = "TOUS";
    private int           nbVentesJour    = 0;
    private BigDecimal    caTotaleJour    = BigDecimal.ZERO;

    @Override
    public void initialize(URL url, ResourceBundle rb) {
        configurerTopbar();
        configurerHorloge();
        configurerTableTicket();
        chargerProduits();
        nouveauTicket();
    }

    // ─────────────────────────────────────────────────────────────
    //  TOPBAR
    // ─────────────────────────────────────────────────────────────
    private void configurerTopbar() {
        if (sm.getCaisseCourante() != null)
            lblCaisse.setText("📍 " + sm.getCaisseCourante().getNom());
        if (sm.getUtilisateurConnecte() != null) {
            lblUser.setText(sm.getUtilisateurConnecte().getNomComplet());
            lblRole.setText(sm.getUtilisateurConnecte().getRole().getLibelle());
        }
    }

    private void configurerHorloge() {
        Timeline horloge = new Timeline(new KeyFrame(Duration.seconds(1), e ->
            lblHeure.setText(LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")))
        ));
        horloge.setCycleCount(Animation.INDEFINITE);
        horloge.play();
        lblHeure.setText(LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")));
    }

    // ─────────────────────────────────────────────────────────────
    //  CHARGEMENT PRODUITS (thread background)
    // ─────────────────────────────────────────────────────────────
    private void chargerProduits() {
        Task<List<Produit>> task = new Task<>() {
            @Override protected List<Produit> call() {
                return produitDAO.findActifs();
            }
        };
        task.setOnSucceeded(e -> {
            tousLesProduits = task.getValue();
            lblNbProduits.setText(tousLesProduits.size() + " produits");
            construireBoutonsFamilles();
            afficherProduits(tousLesProduits);
        });
        task.setOnFailed(e -> {
            lblStatutDB.setText("● DB: Erreur");
            lblStatutDB.getStyleClass().removeAll("statusbar-ok");
            lblStatutDB.getStyleClass().add("statusbar-alerte");
            log.error("Erreur chargement produits", task.getException());
        });
        new Thread(task, "LoadProduits").start();
    }

    private void construireBoutonsFamilles() {
        hbxCategories.getChildren().clear();
        Button btnTous = creerBoutonFamille("Tous", "TOUS");
        btnTous.getStyleClass().add("btn-categorie-actif");
        hbxCategories.getChildren().add(btnTous);

        Map<String, String> familles = new LinkedHashMap<>();
        for (Produit p : tousLesProduits) {
            if (p.getFamilleLibelle() != null) {
                String icone = (p.getFamilleIcone() != null) ? p.getFamilleIcone() + " " : "";
                familles.put(icone + p.getFamilleLibelle(), p.getFamilleLibelle());
            }
        }
        for (Map.Entry<String, String> entry : familles.entrySet()) {
            hbxCategories.getChildren().add(creerBoutonFamille(entry.getKey(), entry.getValue()));
        }
    }

    private Button creerBoutonFamille(String libelle, String code) {
        Button btn = new Button(libelle);
        btn.getStyleClass().add("btn-categorie");
        btn.setOnAction(e -> filtrerParFamille(code, btn));
        return btn;
    }

    private void filtrerParFamille(String familleCode, Button btnClique) {
        familleSelectee = familleCode;
        hbxCategories.getChildren().forEach(n -> n.getStyleClass().remove("btn-categorie-actif"));
        if (btnClique != null) btnClique.getStyleClass().add("btn-categorie-actif");
        if ("TOUS".equals(familleCode)) {
            afficherProduits(tousLesProduits);
        } else {
            List<Produit> filtres = tousLesProduits.stream()
                .filter(p -> familleCode.equals(p.getFamilleLibelle()))
                .toList();
            afficherProduits(filtres);
        }
    }

    // ─────────────────────────────────────────────────────────────
    //  AFFICHAGE DES CARTES PRODUIT AVEC IMAGES
    // ─────────────────────────────────────────────────────────────
    private void afficherProduits(List<Produit> produits) {
        fpProduits.getChildren().clear();
        for (Produit p : produits) {
            fpProduits.getChildren().add(creerCarteProduit(p));
        }
    }

    private VBox creerCarteProduit(Produit produit) {
        VBox card = new VBox(0);
        card.getStyleClass().add("produit-card");
        card.setAlignment(Pos.CENTER);
        card.setPrefWidth(152);
        card.setPrefHeight(130);
        card.setSpacing(0);

        // ── Bande couleur famille (4px en haut)
        Region bande = new Region();
        bande.setPrefHeight(4);
        bande.setMaxWidth(Double.MAX_VALUE);
        String couleur = produit.getFamilleCouleur() != null ? produit.getFamilleCouleur() : "#C8522A";
        bande.setStyle("-fx-background-color:" + couleur + "; -fx-background-radius: 10 10 0 0;");
        card.getChildren().add(bande);

        // ── Image produit (depuis DB ou placeholder)
        Image img = imageService.getImage(produit);
        ImageView iv = new ImageView(img);
        iv.setFitWidth(64);
        iv.setFitHeight(64);
        iv.setPreserveRatio(true);
        iv.setSmooth(true);
        // Clip circulaire
        javafx.scene.shape.Rectangle clip = new javafx.scene.shape.Rectangle(64, 64);
        clip.setArcWidth(12);
        clip.setArcHeight(12);
        iv.setClip(clip);
        VBox.setMargin(iv, new Insets(8, 0, 4, 0));

        // ── Nom
        Label lblNom = new Label(produit.getDesignation());
        lblNom.getStyleClass().add("produit-nom");
        lblNom.setMaxWidth(138);
        lblNom.setWrapText(true);

        // ── Prix
        Label lblPrix = new Label(FormatUtil.fcfa(produit.getPrixVenteTtc()));
        lblPrix.getStyleClass().add("produit-prix");

        // ── Stock
        Label lblStock = new Label();
        if (produit.getStockDisponible() != null) {
            int stock = produit.getStockDisponible().intValue();
            if (stock <= produit.getStockAlerte()) {
                lblStock.setText("⚠ " + stock);
                lblStock.getStyleClass().add("produit-stock-bas");
            } else {
                lblStock.setText("✓ " + stock);
                lblStock.getStyleClass().add("produit-stock-ok");
            }
        }
        VBox.setMargin(lblStock, new Insets(0, 0, 4, 0));

        card.getChildren().addAll(iv, lblNom, lblPrix, lblStock);
        card.setCursor(Cursor.HAND);

        // ── Hover : légère montée de l'image
        card.setOnMouseEntered(e -> iv.setOpacity(0.9));
        card.setOnMouseExited(e -> iv.setOpacity(1.0));
        card.setOnMouseClicked(e -> ajouterAuTicket(produit));

        return card;
    }

    // ─────────────────────────────────────────────────────────────
    //  GESTION TICKET
    // ─────────────────────────────────────────────────────────────
    private void nouveauTicket() {
        venteEnCours = new Vente();
        venteEnCours.setNumeroTicket(sm.genererNumeroTicket());
        if (sm.getSessionCaisse() != null)
            venteEnCours.setSessionId(sm.getSessionCaisse().getId());
        if (sm.getCaisseCourante() != null)
            venteEnCours.setCaisseId(sm.getCaisseCourante().getId());
        if (sm.getUtilisateurConnecte() != null)
            venteEnCours.setCaissierId(sm.getUtilisateurConnecte().getId());
        lblNumTicket.setText("N° " + venteEnCours.getNumeroTicket());
        tvTicket.setItems(FXCollections.observableArrayList(venteEnCours.getLignes()));
        tfClientNom.clear();
        tfClientTel.clear();
        rafraichirTotaux();
    }

    private void ajouterAuTicket(Produit produit) {
        venteEnCours.ajouterLigne(produit, BigDecimal.ONE);
        tvTicket.setItems(FXCollections.observableArrayList(venteEnCours.getLignes()));
        tvTicket.scrollTo(venteEnCours.getLignes().size() - 1);
        rafraichirTotaux();
        afficherToast("✓ " + produit.getDesignation() + " ajouté", "success");
    }

    private void configurerTableTicket() {
        // Colonne Article avec mini-image
        colProduit.setCellFactory(col -> new TableCell<>() {
            private final ImageView miniImg = new ImageView();
            private final Label    lblNom  = new Label();
            private final HBox     hbox    = new HBox(6, miniImg, lblNom);
            {
                miniImg.setFitWidth(28);
                miniImg.setFitHeight(28);
                miniImg.setPreserveRatio(true);
                miniImg.setSmooth(true);
                javafx.scene.shape.Rectangle clip = new javafx.scene.shape.Rectangle(28, 28);
                clip.setArcWidth(6); clip.setArcHeight(6);
                miniImg.setClip(clip);
                lblNom.setStyle("-fx-font-size:12px; -fx-text-fill:#3D2010; -fx-wrap-text:true;");
                hbox.setAlignment(Pos.CENTER_LEFT);
            }
            @Override protected void updateItem(String v, boolean empty) {
                super.updateItem(v, empty);
                if (empty || getTableRow() == null || getTableRow().getItem() == null) {
                    setGraphic(null); return;
                }
                LigneTicket l = (LigneTicket) getTableRow().getItem();
                if (l == null) { setGraphic(null); return; }
                Image img = imageService.getImage(l.getProduit());
                miniImg.setImage(img);
                lblNom.setText(l.getProduit().getDesignation());
                setGraphic(hbox);
            }
        });
        colProduit.setCellValueFactory(c ->
            new javafx.beans.property.SimpleStringProperty(
                c.getValue().getProduit().getDesignation()));

        colQte.setCellValueFactory(c ->
            new javafx.beans.property.SimpleObjectProperty<>(c.getValue().getQuantite()));
        colQte.setCellFactory(col -> new TableCell<>() {
            @Override protected void updateItem(BigDecimal q, boolean empty) {
                super.updateItem(q, empty);
                if (empty || q == null) { setText(null); return; }
                setText(q.stripTrailingZeros().toPlainString());
                setStyle("-fx-alignment:CENTER;");
                setOnMouseClicked(e -> {
                    if (e.getClickCount() == 2 && getTableRow() != null
                            && !getTableRow().isEmpty())
                        modifierQuantite(getIndex());
                });
            }
        });

        colPrix.setCellValueFactory(c ->
            new javafx.beans.property.SimpleObjectProperty<>(c.getValue().getPrixUnitaire()));
        colPrix.setCellFactory(col -> new TableCell<>() {
            @Override protected void updateItem(BigDecimal v, boolean empty) {
                super.updateItem(v, empty);
                if (empty || v == null) { setText(null); return; }
                setText(FormatUtil.fcfa(v));
                setStyle("-fx-alignment:CENTER-RIGHT;");
            }
        });

        colMontant.setCellValueFactory(c ->
            new javafx.beans.property.SimpleObjectProperty<>(c.getValue().getMontantTtc()));
        colMontant.setCellFactory(col -> new TableCell<>() {
            @Override protected void updateItem(BigDecimal v, boolean empty) {
                super.updateItem(v, empty);
                if (empty || v == null) { setText(null); return; }
                setText(FormatUtil.fcfa(v));
                setStyle("-fx-alignment:CENTER-RIGHT; -fx-font-weight:bold; -fx-text-fill:#C8522A;");
            }
        });

        colAction.setCellFactory(col -> new TableCell<>() {
            private final Button btnDel = new Button("✕");
            {
                btnDel.setStyle("-fx-background-color:transparent; -fx-text-fill:#C62828;"
                                + " -fx-font-size:14px; -fx-cursor:hand; -fx-padding:2 6;");
                btnDel.setOnAction(e -> {
                    venteEnCours.supprimerLigne(getIndex());
                    tvTicket.setItems(FXCollections.observableArrayList(venteEnCours.getLignes()));
                    rafraichirTotaux();
                });
            }
            @Override protected void updateItem(Void v, boolean empty) {
                super.updateItem(v, empty);
                setGraphic(empty ? null : btnDel);
            }
        });
    }

    private void modifierQuantite(int index) {
        if (index < 0 || index >= venteEnCours.getLignes().size()) return;
        LigneTicket ligne = venteEnCours.getLignes().get(index);
        TextInputDialog dlg = new TextInputDialog(ligne.getQuantite().toPlainString());
        dlg.setTitle("Modifier la quantité");
        dlg.setHeaderText(ligne.getProduit().getDesignation());
        dlg.setContentText("Nouvelle quantité :");
        dlg.showAndWait().ifPresent(s -> {
            try {
                BigDecimal q = new BigDecimal(s.trim());
                if (q.compareTo(BigDecimal.ZERO) > 0) {
                    ligne.setQuantite(q);
                    venteEnCours.recalculer();
                    tvTicket.setItems(FXCollections.observableArrayList(venteEnCours.getLignes()));
                    rafraichirTotaux();
                } else {
                    venteEnCours.supprimerLigne(index);
                    tvTicket.setItems(FXCollections.observableArrayList(venteEnCours.getLignes()));
                    rafraichirTotaux();
                }
            } catch (NumberFormatException ignored) {}
        });
    }

    private void rafraichirTotaux() {
        lblMontantHt.setText(FormatUtil.fcfa(venteEnCours.getMontantHt()));
        lblMontantTva.setText(FormatUtil.fcfa(venteEnCours.getMontantTva()));
        lblTotalTtc.setText(FormatUtil.fcfa(venteEnCours.getMontantTtc()));
        lblNbArticles.setText(venteEnCours.getLignes().size() + " art.");
        boolean hasRemise = venteEnCours.getRemiseMontant().compareTo(BigDecimal.ZERO) > 0;
        hbxRemise.setVisible(hasRemise);
        hbxRemise.setManaged(hasRemise);
        if (hasRemise) lblRemise.setText("-" + FormatUtil.fcfa(venteEnCours.getRemiseMontant()));
        btnPayer.setDisable(venteEnCours.getLignes().isEmpty());
    }

    // ─────────────────────────────────────────────────────────────
    //  ACTIONS FXML
    // ─────────────────────────────────────────────────────────────
    @FXML private void onRecherche() {
        String terme = tfRecherche.getText().trim();
        if (terme.isEmpty()) {
            filtrerParFamille(familleSelectee, null);
        } else {
            List<Produit> filtres = tousLesProduits.stream()
                .filter(p -> p.getDesignation().toLowerCase().contains(terme.toLowerCase()))
                .toList();
            afficherProduits(filtres);
        }
    }

    @FXML private void onCodeBarre() {
        String code = tfCodeBarre.getText().trim();
        if (code.isEmpty()) return;
        produitDAO.findByCodeBarre(code).ifPresentOrElse(
            p -> { ajouterAuTicket(p); tfCodeBarre.clear(); },
            () -> afficherToast("❌ Code-barre inconnu: " + code, "error")
        );
        tfCodeBarre.clear();
    }

    @FXML private void onPayer() {
        if (venteEnCours.getLignes().isEmpty()) return;
        venteEnCours.setClientNom(tfClientNom.getText().trim());
        venteEnCours.setClientTelephone(tfClientTel.getText().trim());
        ouvrirModalPaiement();
    }

    @FXML private void onViderTicket() {
        if (venteEnCours.getLignes().isEmpty()) return;
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
        alert.setTitle("Vider le ticket");
        alert.setHeaderText("Confirmer la suppression");
        alert.setContentText("Vider le ticket " + venteEnCours.getNumeroTicket() + " ?");
        alert.showAndWait().ifPresent(r -> { if (r == ButtonType.OK) nouveauTicket(); });
    }

    @FXML private void onRemise() {
        TextInputDialog dlg = new TextInputDialog("0");
        dlg.setTitle("Remise globale"); dlg.setHeaderText("Remise sur le ticket");
        dlg.setContentText("Pourcentage (%) :");
        dlg.showAndWait().ifPresent(s -> {
            try {
                BigDecimal pct = new BigDecimal(s.trim());
                if (pct.compareTo(BigDecimal.ZERO) >= 0 && pct.compareTo(BigDecimal.valueOf(100)) <= 0) {
                    venteEnCours.setRemisePct(pct);
                    tvTicket.refresh();
                    rafraichirTotaux();
                }
            } catch (NumberFormatException ignored) {}
        });
    }

    @FXML private void onImprimerTicket() {
        String ticket = ticketService.genererTicket(venteEnCours);
        Stage stage = new Stage();
        stage.initModality(Modality.APPLICATION_MODAL);
        stage.setTitle("Aperçu Ticket — " + venteEnCours.getNumeroTicket());
        TextArea ta = new TextArea(ticket);
        ta.setEditable(false);
        ta.setFont(javafx.scene.text.Font.font("Courier New", 12));
        ta.setStyle("-fx-background-color:#1a1a1a; -fx-text-fill:#f0f0f0;");
        Button btnFermer = new Button("Fermer");
        btnFermer.setOnAction(e -> stage.close());
        btnFermer.setStyle("-fx-background-color:#C8522A; -fx-text-fill:white; -fx-padding:8 20;");
        VBox root = new VBox(10, ta, btnFermer);
        root.setPadding(new Insets(12));
        root.setStyle("-fx-background-color:#1a1a1a;");
        VBox.setVgrow(ta, Priority.ALWAYS);
        stage.setScene(new Scene(root, 420, 600));
        stage.show();
    }

    @FXML private void onGestionImages() {
        try {
            FXMLLoader loader = new FXMLLoader(
                getClass().getResource("/sn/medinoise/caisse/fxml/gestion_produits.fxml"));
            Stage stage = new Stage();
            stage.initModality(Modality.APPLICATION_MODAL);
            stage.setTitle("Gestion Images Produits — La Médinoise");
            stage.setScene(new Scene(loader.load()));
            stage.setOnHidden(e -> {
                // Recharger produits après fermeture
                imageService.viderCache();
                chargerProduits();
            });
            stage.show();
        } catch (IOException e) {
            log.error("Erreur ouverture gestion images: {}", e.getMessage(), e);
            afficherToast("❌ Module gestion images indisponible", "error");
        }
    }

    @FXML private void onRapport() {
        try {
            FXMLLoader loader = new FXMLLoader(
                getClass().getResource("/sn/medinoise/caisse/fxml/rapport.fxml"));
            Stage stage = new Stage();
            stage.initModality(Modality.APPLICATION_MODAL);
            stage.setTitle("Rapport de caisse — La Médinoise");
            stage.setScene(new Scene(loader.load()));
            stage.show();
        } catch (IOException e) {
            log.error("Erreur ouverture rapport: {}", e.getMessage(), e);
        }
    }

    @FXML private void onHistorique() {
        afficherToast("📋 Historique en cours de développement…", "info");
    }

    @FXML private void onFermerSession() {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
        alert.setTitle("Fermeture de caisse");
        alert.setHeaderText("Fermer la session caisse ?");
        alert.setContentText("Continuer ?");
        alert.showAndWait().ifPresent(r -> {
            if (r == ButtonType.OK && sm.getSessionCaisse() != null) {
                caisseDAO.fermerSession(sm.getSessionCaisse().getId(), "Fermeture normale");
                afficherToast("✓ Session fermée avec succès", "success");
            }
        });
    }

    @FXML private void onDeconnexion() {
        sm.deconnecter();
        try {
            FXMLLoader loader = new FXMLLoader(
                getClass().getResource("/sn/medinoise/caisse/fxml/login.fxml"));
            Stage stage = (Stage) lblCaisse.getScene().getWindow();
            stage.setScene(new Scene(loader.load()));
            stage.setMaximized(false);
            stage.centerOnScreen();
        } catch (IOException e) {
            log.error("Erreur déconnexion: {}", e.getMessage(), e);
        }
    }

    // ─────────────────────────────────────────────────────────────
    //  MODAL PAIEMENT
    // ─────────────────────────────────────────────────────────────
    private void ouvrirModalPaiement() {
        try {
            FXMLLoader loader = new FXMLLoader(
                getClass().getResource("/sn/medinoise/caisse/fxml/paiement.fxml"));
            Stage stage = new Stage();
            stage.initModality(Modality.APPLICATION_MODAL);
            stage.setTitle("Encaissement");
            stage.setScene(new Scene(loader.load()));
            PaiementController ctrl = loader.getController();
            ctrl.initialiser(venteEnCours, stage, vente -> {
                int id = venteDAO.sauvegarder(vente);
                if (id > 0) {
                    nbVentesJour++;
                    caTotaleJour = caTotaleJour.add(vente.getMontantTtc());
                    lblNbVentes.setText(nbVentesJour + " ventes");
                    lblCaTotale.setText("CA: " + FormatUtil.fcfa(caTotaleJour));
                    afficherToast("✅ Vente " + vente.getNumeroTicket() + " enregistrée !", "success");
                    nouveauTicket();
                } else {
                    afficherToast("❌ Erreur enregistrement vente", "error");
                }
            });
            stage.showAndWait();
        } catch (IOException e) {
            log.error("Erreur modal paiement: {}", e.getMessage(), e);
        }
    }

    // ─────────────────────────────────────────────────────────────
    //  TOAST — utilise rootStack (StackPane injecté du FXML)
    // ─────────────────────────────────────────────────────────────
    private void afficherToast(String message, String type) {
        Platform.runLater(() -> {
            if (rootStack == null) return;
            Label toast = new Label(message);
            toast.getStyleClass().addAll("toast", "toast-" + type);
            toast.setOpacity(0);
            StackPane.setAlignment(toast, Pos.BOTTOM_CENTER);
            StackPane.setMargin(toast, new Insets(0, 0, 40, 0));
            rootStack.getChildren().add(toast);
            javafx.animation.FadeTransition ft =
                new javafx.animation.FadeTransition(Duration.millis(300), toast);
            ft.setToValue(1.0);
            ft.setOnFinished(e -> {
                javafx.animation.PauseTransition pt =
                    new javafx.animation.PauseTransition(Duration.seconds(2));
                pt.setOnFinished(e2 -> {
                    javafx.animation.FadeTransition fo =
                        new javafx.animation.FadeTransition(Duration.millis(400), toast);
                    fo.setToValue(0);
                    fo.setOnFinished(e3 -> rootStack.getChildren().remove(toast));
                    fo.play();
                });
                pt.play();
            });
            ft.play();
        });
    }
}
