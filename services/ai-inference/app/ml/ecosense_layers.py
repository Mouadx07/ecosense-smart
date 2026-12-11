"""Couches personnalisées EcoSense (générées par le notebook V3.1). Importer AVANT keras.models.load_model."""
import keras
import tensorflow as tf
from keras import layers


@keras.saving.register_keras_serializable(package="ecosense")
class PositionEmbedding(layers.Layer):
    """Encodage de position appris : donne au Transformer l'ordre chronologique de la fenêtre."""
    def __init__(self, maxlen, d_model, **kw):
        super().__init__(**kw)
        self.maxlen, self.d_model = int(maxlen), int(d_model)
        self.emb = layers.Embedding(self.maxlen, self.d_model)

    def build(self, input_shape):
        self.emb.build((None, self.maxlen))
        super().build(input_shape)

    def call(self, x):
        return x + self.emb(tf.range(tf.shape(x)[1]))

    def get_config(self):
        c = super().get_config()
        c.update(maxlen=self.maxlen, d_model=self.d_model)
        return c


@keras.saving.register_keras_serializable(package="ecosense")
class SeasonalAnchor(layers.Layer):
    """
    V3.1 - Prévision ancrée : y(t+h) = g * référence journalière + (1 - g) * persistance + correction.
    Les deux ancres sont lues dans la fenêtre d'entrée (valeurs normalisées, ffill limité), le poids g est
    appris par horizon et par variable (initialisé à 0,5) ; le réseau n'apprend que la correction.
    Référence journalière pour l'horizon h : valeur à l'heure t + h - 24, toujours dans la fenêtre (W >= 24).
    """
    def __init__(self, horizons, n_vars, **kw):
        super().__init__(**kw)
        self.horizons, self.n_vars = [int(h) for h in horizons], int(n_vars)

    def build(self, input_shape):
        self.gate = self.add_weight(name="gate", shape=(len(self.horizons), self.n_vars), initializer="zeros", trainable=True)
        super().build(input_shape)

    def call(self, inputs):
        x, corr = inputs                       # x : (B, W, F_in) ; corr : (B, n_h, F)
        w = x.shape[1]
        vals = x[:, :, :self.n_vars]           # les F premiers canaux = valeurs normalisées
        pers = vals[:, -1, :]
        daily = tf.stack([vals[:, w - 1 + h - 24, :] for h in self.horizons], axis=1)
        g = tf.sigmoid(self.gate)[None, :, :]
        return g * daily + (1.0 - g) * pers[:, None, :] + corr

    def get_config(self):
        c = super().get_config()
        c.update(horizons=self.horizons, n_vars=self.n_vars)
        return c
