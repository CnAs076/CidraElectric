package es.imovil.cidraelectric.ui.adapter

import android.content.res.ColorStateList
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.ImageView
import androidx.core.content.ContextCompat
import androidx.core.widget.ImageViewCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.google.android.material.color.MaterialColors
import es.imovil.cidraelectric.R
import es.imovil.cidraelectric.databinding.ItemPuntoRecargaBinding
import es.imovil.cidraelectric.model.PuntoRecarga
import es.imovil.cidraelectric.ui.util.ChargingUi
import es.imovil.cidraelectric.ui.util.OperatorLogos
import java.util.Locale

class PuntosAdapter(
    private val onPuntoClick: (PuntoRecarga) -> Unit,
    private val onFavoriteClick: (PuntoRecarga) -> Unit,
) : ListAdapter<PuntoRecarga, PuntosAdapter.ViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemPuntoRecargaBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false,
        )
        return ViewHolder(binding, onPuntoClick, onFavoriteClick)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    class ViewHolder(
        private val binding: ItemPuntoRecargaBinding,
        private val onPuntoClick: (PuntoRecarga) -> Unit,
        private val onFavoriteClick: (PuntoRecarga) -> Unit,
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(punto: PuntoRecarga) {
            val ctx = binding.root.context
            binding.imageMiniatura.tag = punto.id
            // Prioridad: foto del sitio (thumbnail en lista) -> logo operador.
            val urlFotoSitio = punto.thumbnailUrl?.takeIf { it.isNotBlank() }
            val logoRes = PuntosAdapter.getOperatorLogo(punto.operatorInfo?.title)
            // Si el logo es claro (p. ej. PowerDot) usamos un fondo oscuro para que se lea.
            // Cuando hay foto real ignoramos esto: la foto se ve bien sobre cualquier fondo.
            val fondoOscuro = urlFotoSitio == null &&
                OperatorLogos.necesitaFondoOscuro(punto.operatorInfo?.title)
            binding.frameMiniaturaContenedor.setBackgroundResource(
                if (fondoOscuro) R.drawable.bg_miniatura_operador_oscuro
                else R.drawable.bg_miniatura_operador,
            )
            // Reset inmediato para evitar ghosting por reciclaje.
            binding.imageMiniatura.setImageResource(R.drawable.img_photo_loading_placeholder)
            if (urlFotoSitio == null) {
                // Solo logo operador: encajar entero y centrado (centerCrop recorta logos anchos).
                binding.imageMiniatura.scaleType = ImageView.ScaleType.FIT_CENTER
                binding.imageMiniatura.load(logoRes) {
                    placeholder(R.drawable.img_photo_loading_placeholder)
                    crossfade(true)
                }
            } else {
                binding.imageMiniatura.scaleType = ImageView.ScaleType.CENTER_CROP
                binding.imageMiniatura.load(urlFotoSitio) {
                    placeholder(R.drawable.img_photo_loading_placeholder)
                    error(logoRes)
                    fallback(logoRes)
                    crossfade(true)
                    listener(
                        onSuccess = { _, _ ->
                            if (binding.imageMiniatura.tag == punto.id) {
                                binding.imageMiniatura.scaleType = ImageView.ScaleType.CENTER_CROP
                            }
                        },
                        onError = { _, _ ->
                            if (binding.imageMiniatura.tag == punto.id) {
                                binding.imageMiniatura.scaleType = ImageView.ScaleType.FIT_CENTER
                            }
                        },
                    )
                }
            }

            val info = punto.addressInfo
            binding.textTitulo.text = info?.title?.takeIf { it.isNotBlank() }
                ?: ctx.getString(R.string.punto_titulo_fallback, punto.id)

            val partes = listOfNotNull(
                info?.addressLine1?.takeIf { it.isNotBlank() },
                info?.town?.takeIf { it.isNotBlank() },
            )
            binding.textDireccion.text = partes.joinToString(", ")
                .ifBlank { ctx.getString(R.string.punto_sin_direccion) }

            val rayo = ctx.getString(R.string.icono_rayo) + "\u00A0"
            val maxKw = punto.connections?.mapNotNull { it.powerKw }?.maxOrNull()
            binding.textPotencia.text = maxKw?.let {
                rayo + String.format(Locale.getDefault(), "%.1f kW", it)
            } ?: (rayo + "— kW")
            val boltColor = ContextCompat.getColor(ctx, ChargingUi.powerBoltColorRes(maxKw))
            ImageViewCompat.setImageTintList(
                binding.imageBoltLista,
                ColorStateList.valueOf(boltColor),
            )

            binding.stripConectoresIcons.removeAllViews()
            val iconPx = TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP,
                26f,
                ctx.resources.displayMetrics,
            ).toInt()
            val ids = punto.connections?.mapNotNull { it.connectionTypeId }?.distinct()?.take(4).orEmpty()
            ids.forEachIndexed { index, typeId ->
                val iv = ImageView(ctx).apply {
                    layoutParams = ViewGroup.MarginLayoutParams(iconPx, iconPx).apply {
                        if (index > 0) {
                            marginStart = (4 * ctx.resources.displayMetrics.density).toInt()
                        }
                    }
                    setImageResource(PuntosAdapter.getConnectorIcon(typeId))
                    scaleType = ImageView.ScaleType.FIT_CENTER
                }
                binding.stripConectoresIcons.addView(iv)
            }

            if (punto.isFavorite) {
                binding.buttonFavorito.setImageResource(android.R.drawable.star_big_on)
                binding.buttonFavorito.imageTintList = ColorStateList.valueOf(
                    MaterialColors.getColor(
                        binding.buttonFavorito,
                        com.google.android.material.R.attr.colorSecondary,
                        ContextCompat.getColor(ctx, android.R.color.holo_orange_light),
                    ),
                )
            } else {
                binding.buttonFavorito.setImageResource(android.R.drawable.star_big_off)
                binding.buttonFavorito.imageTintList = ColorStateList.valueOf(
                    ContextCompat.getColor(ctx, android.R.color.darker_gray),
                )
            }

            binding.root.setOnClickListener { onPuntoClick(punto) }
            binding.buttonFavorito.setOnClickListener { onFavoriteClick(punto) }
        }
    }

    private object DiffCallback : DiffUtil.ItemCallback<PuntoRecarga>() {
        override fun areItemsTheSame(oldItem: PuntoRecarga, newItem: PuntoRecarga): Boolean =
            oldItem.id == newItem.id

        override fun areContentsTheSame(oldItem: PuntoRecarga, newItem: PuntoRecarga): Boolean =
            oldItem == newItem
    }

    companion object {
        fun getConnectorIcon(connectionTypeId: Int): Int =
            ChargingUi.getConnectorIcon(connectionTypeId)

        fun getOperatorLogo(operatorName: String?): Int =
            OperatorLogos.getOperatorLogo(operatorName)
    }
}
