-- ============================================================
--  LA MÉDINOISE — Migration: Ajout images produits (BYTEA)
--  Exécuter APRÈS schema.sql si la colonne n'existe pas encore
-- ============================================================

-- 1. Ajouter la colonne image_data si elle n'existe pas
ALTER TABLE produits ADD COLUMN IF NOT EXISTS image_data BYTEA;

-- 2. Vérification
DO $$
BEGIN
    IF EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_name='produits' AND column_name='image_data'
    ) THEN
        RAISE NOTICE '✓ Colonne image_data présente dans la table produits';
    ELSE
        RAISE EXCEPTION '✗ Colonne image_data manquante !';
    END IF;
END $$;

-- 3. Note: Les images sont insérées via le module admin JavaFX
--    (Topbar → bouton "Images" → sélectionner produit → "Image par défaut")
--    ou via le fichier insert_images.sql (généré automatiquement)

-- 4. Pour insérer manuellement une image via psql:
-- UPDATE produits SET image_data = pg_read_binary_file('/chemin/vers/image.png')
-- WHERE reference = 'P001';

