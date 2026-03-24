-- ============================================================
--  LA MÉDINOISE DE DAKAR — Schéma Base de Données PostgreSQL
--  Application Multi-Caisse Boulangerie-Pâtisserie
-- ============================================================

CREATE EXTENSION IF NOT EXISTS "uuid-ossp";

-- RÔLES & UTILISATEURS
CREATE TYPE role_utilisateur AS ENUM (
    'CAISSIER','RESPONSABLE_CAISSE','COMPTABLE_MATIERES',
    'ORDONNATEUR_MATIERES','MAGASINIER_FICHISTE','SERVICE_DEMANDEUR','ADMIN'
);

CREATE TABLE utilisateurs (
    id            SERIAL PRIMARY KEY,
    matricule     VARCHAR(20) UNIQUE NOT NULL,
    nom           VARCHAR(100) NOT NULL,
    prenom        VARCHAR(100) NOT NULL,
    email         VARCHAR(150) UNIQUE,
    telephone     VARCHAR(20),
    mot_de_passe  VARCHAR(255) NOT NULL,
    role          role_utilisateur NOT NULL DEFAULT 'CAISSIER',
    actif         BOOLEAN NOT NULL DEFAULT TRUE,
    photo_path    VARCHAR(255),
    created_at    TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at    TIMESTAMP NOT NULL DEFAULT NOW()
);

-- CAISSES
CREATE TABLE caisses (
    id           SERIAL PRIMARY KEY,
    code         VARCHAR(20) UNIQUE NOT NULL,
    nom          VARCHAR(100) NOT NULL,
    localisation VARCHAR(100),
    actif        BOOLEAN NOT NULL DEFAULT TRUE,
    created_at   TIMESTAMP NOT NULL DEFAULT NOW()
);

CREATE TABLE sessions_caisse (
    id              SERIAL PRIMARY KEY,
    caisse_id       INTEGER NOT NULL REFERENCES caisses(id),
    utilisateur_id  INTEGER NOT NULL REFERENCES utilisateurs(id),
    date_ouverture  TIMESTAMP NOT NULL DEFAULT NOW(),
    date_fermeture  TIMESTAMP,
    fond_caisse     NUMERIC(12,2) NOT NULL DEFAULT 0,
    total_especes   NUMERIC(12,2) NOT NULL DEFAULT 0,
    total_wave      NUMERIC(12,2) NOT NULL DEFAULT 0,
    total_om        NUMERIC(12,2) NOT NULL DEFAULT 0,
    total_free      NUMERIC(12,2) NOT NULL DEFAULT 0,
    total_credit    NUMERIC(12,2) NOT NULL DEFAULT 0,
    statut          VARCHAR(20) NOT NULL DEFAULT 'OUVERTE',
    observations    TEXT
);

-- CATALOGUE PRODUITS
CREATE TABLE familles (
    id      SERIAL PRIMARY KEY,
    code    VARCHAR(20) UNIQUE NOT NULL,
    libelle VARCHAR(100) NOT NULL,
    couleur VARCHAR(10) DEFAULT '#FF6B35',
    icone   VARCHAR(50)
);

CREATE TABLE categories (
    id         SERIAL PRIMARY KEY,
    famille_id INTEGER REFERENCES familles(id),
    code       VARCHAR(20) UNIQUE NOT NULL,
    libelle    VARCHAR(100) NOT NULL
);

CREATE TABLE produits (
    id              SERIAL PRIMARY KEY,
    reference       VARCHAR(50) UNIQUE NOT NULL,
    designation     VARCHAR(200) NOT NULL,
    categorie_id    INTEGER REFERENCES categories(id),
    prix_vente_ttc  NUMERIC(10,2) NOT NULL,
    prix_achat_ht   NUMERIC(10,2),
    tva_taux        NUMERIC(5,2) NOT NULL DEFAULT 18.00,
    unite_vente     VARCHAR(20) NOT NULL DEFAULT 'PIECE',
    stock_alerte    INTEGER DEFAULT 10,
    actif           BOOLEAN NOT NULL DEFAULT TRUE,
    description     TEXT,
    image_path      VARCHAR(255),
    code_barre      VARCHAR(50),
    created_at      TIMESTAMP NOT NULL DEFAULT NOW()
);

-- VENTES
CREATE TYPE statut_vente AS ENUM ('EN_COURS','VALIDEE','ANNULEE','REMBOURSEE');
CREATE TYPE mode_paiement AS ENUM ('ESPECES','WAVE','ORANGE_MONEY','FREE_MONEY','CREDIT','MIXTE');

CREATE TABLE ventes (
    id               SERIAL PRIMARY KEY,
    numero_ticket    VARCHAR(30) UNIQUE NOT NULL,
    session_id       INTEGER NOT NULL REFERENCES sessions_caisse(id),
    caisse_id        INTEGER NOT NULL REFERENCES caisses(id),
    caissier_id      INTEGER NOT NULL REFERENCES utilisateurs(id),
    date_vente       TIMESTAMP NOT NULL DEFAULT NOW(),
    montant_ht       NUMERIC(12,2) NOT NULL DEFAULT 0,
    montant_tva      NUMERIC(12,2) NOT NULL DEFAULT 0,
    montant_ttc      NUMERIC(12,2) NOT NULL DEFAULT 0,
    remise_pct       NUMERIC(5,2) NOT NULL DEFAULT 0,
    remise_montant   NUMERIC(12,2) NOT NULL DEFAULT 0,
    montant_paye     NUMERIC(12,2) NOT NULL DEFAULT 0,
    monnaie_rendue   NUMERIC(12,2) NOT NULL DEFAULT 0,
    mode_paiement    mode_paiement NOT NULL DEFAULT 'ESPECES',
    statut           statut_vente NOT NULL DEFAULT 'EN_COURS',
    client_nom       VARCHAR(150),
    client_telephone VARCHAR(20),
    reference_paiement VARCHAR(100),
    observations     TEXT,
    imprime          BOOLEAN NOT NULL DEFAULT FALSE
);

CREATE TABLE lignes_vente (
    id              SERIAL PRIMARY KEY,
    vente_id        INTEGER NOT NULL REFERENCES ventes(id) ON DELETE CASCADE,
    produit_id      INTEGER NOT NULL REFERENCES produits(id),
    designation     VARCHAR(200) NOT NULL,
    quantite        NUMERIC(10,3) NOT NULL,
    prix_unitaire   NUMERIC(10,2) NOT NULL,
    tva_taux        NUMERIC(5,2) NOT NULL DEFAULT 18.00,
    remise_pct      NUMERIC(5,2) NOT NULL DEFAULT 0,
    montant_ht      NUMERIC(12,2) NOT NULL,
    montant_ttc     NUMERIC(12,2) NOT NULL
);

-- STOCK & MAGASIN
CREATE TABLE entrepots (
    id             SERIAL PRIMARY KEY,
    code           VARCHAR(20) UNIQUE NOT NULL,
    nom            VARCHAR(100) NOT NULL,
    responsable_id INTEGER REFERENCES utilisateurs(id)
);

CREATE TABLE stocks (
    id          SERIAL PRIMARY KEY,
    produit_id  INTEGER NOT NULL REFERENCES produits(id),
    entrepot_id INTEGER NOT NULL REFERENCES entrepots(id),
    quantite    NUMERIC(12,3) NOT NULL DEFAULT 0,
    cout_moyen  NUMERIC(10,2),
    updated_at  TIMESTAMP NOT NULL DEFAULT NOW(),
    UNIQUE(produit_id, entrepot_id)
);

CREATE TYPE type_mouvement AS ENUM (
    'ENTREE_ACHAT','ENTREE_RETOUR','SORTIE_VENTE','SORTIE_TRANSFERT',
    'AJUSTEMENT_POSITIF','AJUSTEMENT_NEGATIF','TRANSFERT_INTERNE'
);

CREATE TABLE mouvements_stock (
    id              SERIAL PRIMARY KEY,
    produit_id      INTEGER NOT NULL REFERENCES produits(id),
    entrepot_id     INTEGER NOT NULL REFERENCES entrepots(id),
    type_mouvement  type_mouvement NOT NULL,
    quantite        NUMERIC(12,3) NOT NULL,
    quantite_avant  NUMERIC(12,3) NOT NULL,
    quantite_apres  NUMERIC(12,3) NOT NULL,
    cout_unitaire   NUMERIC(10,2),
    reference_doc   VARCHAR(100),
    utilisateur_id  INTEGER REFERENCES utilisateurs(id),
    date_mouvement  TIMESTAMP NOT NULL DEFAULT NOW(),
    observations    TEXT
);

-- COMPTABILITÉ MATIÈRES
CREATE TABLE fournisseurs (
    id        SERIAL PRIMARY KEY,
    code      VARCHAR(20) UNIQUE NOT NULL,
    nom       VARCHAR(150) NOT NULL,
    adresse   TEXT,
    telephone VARCHAR(20),
    email     VARCHAR(150),
    ninea     VARCHAR(50),
    rc        VARCHAR(50)
);

CREATE TABLE bons_commande (
    id                    SERIAL PRIMARY KEY,
    numero                VARCHAR(30) UNIQUE NOT NULL,
    fournisseur_id        INTEGER REFERENCES fournisseurs(id),
    demandeur_id          INTEGER REFERENCES utilisateurs(id),
    ordonnateur_id        INTEGER REFERENCES utilisateurs(id),
    date_commande         TIMESTAMP NOT NULL DEFAULT NOW(),
    date_livraison_prevue DATE,
    statut                VARCHAR(30) NOT NULL DEFAULT 'BROUILLON',
    montant_total         NUMERIC(12,2) NOT NULL DEFAULT 0,
    observations          TEXT
);

CREATE TABLE lignes_commande (
    id            SERIAL PRIMARY KEY,
    bc_id         INTEGER NOT NULL REFERENCES bons_commande(id) ON DELETE CASCADE,
    produit_id    INTEGER NOT NULL REFERENCES produits(id),
    quantite      NUMERIC(10,3) NOT NULL,
    prix_unitaire NUMERIC(10,2) NOT NULL,
    montant       NUMERIC(12,2) NOT NULL
);

-- DONNÉES INITIALES
INSERT INTO caisses (code, nom, localisation) VALUES
    ('C001', 'Caisse Principale',  'Accueil Boutique'),
    ('C002', 'Caisse Salon de Thé','Salon 1er étage'),
    ('C003', 'Caisse Livraison',   'Comptoir livraisons');

INSERT INTO familles (code, libelle, couleur, icone) VALUES
    ('PAIN',   'Pains & Baguettes',    '#D4542A', 'bread'),
    ('PATISS', 'Pâtisseries',          '#C8956C', 'cake'),
    ('VIENNO', 'Viennoiseries',        '#E8A020', 'croissant'),
    ('BOISSON','Boissons',             '#2E86AB', 'coffee'),
    ('TRAITEU','Traiteur',             '#4CAF50', 'sandwich'),
    ('DIVERS', 'Divers',               '#9C27B0', 'bag');

INSERT INTO categories (famille_id, code, libelle) VALUES
    (1,'BAGUETTE','Baguettes & Pains'),
    (1,'PAIN_SPEC','Pains Spéciaux'),
    (2,'GATEAU','Gâteaux & Entremets'),
    (2,'TARTE','Tartes & Tartelettes'),
    (3,'CROISSANT','Croissants'),
    (3,'BRIOCHE','Brioches'),
    (4,'CAFE','Café & Thé'),
    (4,'JUS','Jus & Boissons Froides'),
    (5,'SANDWICH','Sandwichs');

INSERT INTO produits (reference, designation, categorie_id, prix_vente_ttc, tva_taux, unite_vente) VALUES
    ('P001','Baguette Tradition',         1,   250, 18,'PIECE'),
    ('P002','Pain de Mie',                1,  1500, 18,'PIECE'),
    ('P003','Pain Complet',               1,   500, 18,'PIECE'),
    ('P004','Pain Beurre',                1,   150, 18,'PIECE'),
    ('P005','Baguette Spéciale Médinoise',1,   350, 18,'PIECE'),
    ('P006','Croissant Beurre',           5,   500, 18,'PIECE'),
    ('P007','Pain au Chocolat',           5,   600, 18,'PIECE'),
    ('P008','Brioche Simple',             6,   750, 18,'PIECE'),
    ('P009','Brioche Fourrée Chocolat',   6,  1200, 18,'PIECE'),
    ('P010','Tarte aux Pommes (part)',    4,  1500, 18,'PIECE'),
    ('P011','Éclair Chocolat',            3,   800, 18,'PIECE'),
    ('P012','Millefeuille',               3,  1500, 18,'PIECE'),
    ('P013','Gâteau Anniversaire',        3, 25000, 18,'PIECE'),
    ('P014','Café Espresso',              7,   500,  0,'PIECE'),
    ('P015','Café au Lait',               7,   750,  0,'PIECE'),
    ('P016','Thé à la Menthe',            7,   500,  0,'PIECE'),
    ('P017','Jus Orange Frais',           8,  1500,  0,'VERRE'),
    ('P018','Sandwich Poulet-Mayo',       9,  3000, 18,'PIECE'),
    ('P019','Sandwich Thon',              9,  2500, 18,'PIECE'),
    ('P020','Plateau Petit-Déjeuner',     9,  5000, 18,'PIECE');

-- mot de passe: Admin@2024 (BCrypt)
INSERT INTO utilisateurs (matricule, nom, prenom, email, mot_de_passe, role) VALUES
    ('ADM001','Diallo', 'Mamadou',  'admin@medinoise.sn',     '$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LPVyNj5zNGi','ADMIN'),
    ('CAI001','Ndiaye', 'Fatou',    'caisse1@medinoise.sn',   '$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LPVyNj5zNGi','CAISSIER'),
    ('CAI002','Sow',    'Aminata',  'caisse2@medinoise.sn',   '$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LPVyNj5zNGi','CAISSIER'),
    ('RES001','Ba',     'Ibrahima', 'resp@medinoise.sn',      '$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LPVyNj5zNGi','RESPONSABLE_CAISSE'),
    ('CPT001','Camara', 'Oumar',    'comptable@medinoise.sn', '$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LPVyNj5zNGi','COMPTABLE_MATIERES'),
    ('ORD001','Kouyaté','Seydou',   'ordo@medinoise.sn',      '$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LPVyNj5zNGi','ORDONNATEUR_MATIERES'),
    ('MAG001','Traoré', 'Moussa',   'magasin@medinoise.sn',   '$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LPVyNj5zNGi','MAGASINIER_FICHISTE'),
    ('SRV001','Dieng',  'Aissatou', 'service@medinoise.sn',   '$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LPVyNj5zNGi','SERVICE_DEMANDEUR');

INSERT INTO entrepots (code, nom, responsable_id) VALUES ('ENT001','Magasin Principal Médinoise',7);

INSERT INTO stocks (produit_id, entrepot_id, quantite, cout_moyen)
SELECT id, 1, 50, prix_vente_ttc * 0.4 FROM produits;

CREATE OR REPLACE VIEW v_rapport_journalier AS
SELECT c.nom AS caisse, DATE(v.date_vente) AS date_vente,
    COUNT(v.id) AS nb_tickets, SUM(v.montant_ttc) AS ca_total,
    SUM(CASE WHEN v.mode_paiement='ESPECES'      THEN v.montant_paye ELSE 0 END) AS especes,
    SUM(CASE WHEN v.mode_paiement='WAVE'         THEN v.montant_paye ELSE 0 END) AS wave,
    SUM(CASE WHEN v.mode_paiement='ORANGE_MONEY' THEN v.montant_paye ELSE 0 END) AS orange_money,
    SUM(CASE WHEN v.mode_paiement='FREE_MONEY'   THEN v.montant_paye ELSE 0 END) AS free_money
FROM ventes v JOIN caisses c ON c.id=v.caisse_id
WHERE v.statut='VALIDEE'
GROUP BY c.nom, DATE(v.date_vente);

CREATE OR REPLACE VIEW v_stock_alerte AS
SELECT p.reference, p.designation, s.quantite, p.stock_alerte, e.nom AS entrepot
FROM stocks s JOIN produits p ON p.id=s.produit_id JOIN entrepots e ON e.id=s.entrepot_id
WHERE s.quantite <= p.stock_alerte;
