package es.imovil.cidraelectric.ui.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import es.imovil.cidraelectric.R
import es.imovil.cidraelectric.databinding.ItemTipoConectorBinding
import es.imovil.cidraelectric.model.TipoConectorOpcion
import es.imovil.cidraelectric.ui.util.ChargingUi

/**
 * Adapter para la lista del BottomSheet de selección de tipos de conector.
 *
 * Cada fila pinta el icono oficial del conector ([ChargingUi.getConnectorIcon]),
 * la etiqueta legible y el número de puntos del dataset que ofrecen ese tipo.
 * Mantiene en memoria el conjunto de IDs marcados; el llamador lo consulta al
 * cerrar el sheet.
 */
class TiposConectorAdapter(
    private val seleccionInicial: Set<Int>,
    private val onCambioSeleccion: (Set<Int>) -> Unit,
) : ListAdapter<TipoConectorOpcion, TiposConectorAdapter.TipoVH>(DIFF) {

    private val seleccionActual: MutableSet<Int> = seleccionInicial.toMutableSet()

    fun seleccionActual(): Set<Int> = seleccionActual.toSet()

    fun reemplazarSeleccion(nueva: Set<Int>) {
        seleccionActual.clear()
        seleccionActual.addAll(nueva)
        // Si la lista está vacía no hace falta notificar nada; además evita
        // pasar `itemCount = 0` que algunas versiones de RecyclerView avisan
        // como rango "no útil".
        if (itemCount > 0) notifyItemRangeChanged(0, itemCount)
        onCambioSeleccion(seleccionActual.toSet())
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TipoVH {
        val inflater = LayoutInflater.from(parent.context)
        val binding = ItemTipoConectorBinding.inflate(inflater, parent, false)
        return TipoVH(binding)
    }

    override fun onBindViewHolder(holder: TipoVH, position: Int) {
        holder.bind(getItem(position))
    }

    inner class TipoVH(
        private val binding: ItemTipoConectorBinding,
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(opcion: TipoConectorOpcion) {
            val ctx = binding.root.context
            binding.imageIconoConector.setImageResource(ChargingUi.getConnectorIcon(opcion.id))
            binding.textNombreConector.text = opcion.etiquetaResId?.let { ctx.getString(it) }
                ?: ctx.getString(R.string.connector_type_fallback, opcion.id)
            binding.textConteoConector.text = if (opcion.numPuntos == 1) {
                binding.root.context.getString(R.string.conectores_conteo_punto)
            } else {
                binding.root.context.getString(
                    R.string.conectores_conteo_puntos,
                    opcion.numPuntos,
                )
            }
            binding.checkBoxConector.isChecked = opcion.id in seleccionActual

            binding.root.setOnClickListener { alternar(opcion.id) }
        }

        private fun alternar(id: Int) {
            if (id in seleccionActual) seleccionActual.remove(id) else seleccionActual.add(id)
            // Usamos `bindingAdapterPosition` (sustituto recomendado de
            // `adapterPosition` desde RecyclerView 1.2). Si el ViewHolder ya
            // está reciclado o pendiente de re-bind, su posición será
            // `NO_POSITION`; en ese caso evitamos `notifyItemChanged` para
            // no lanzar un cambio sobre una posición inválida — la próxima
            // vez que el sistema rebindee la fila, leerá `seleccionActual`
            // y mostrará el estado correcto.
            val pos = bindingAdapterPosition
            if (pos != RecyclerView.NO_POSITION) {
                notifyItemChanged(pos)
            }
            onCambioSeleccion(seleccionActual.toSet())
        }
    }

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<TipoConectorOpcion>() {
            override fun areItemsTheSame(o: TipoConectorOpcion, n: TipoConectorOpcion) = o.id == n.id
            override fun areContentsTheSame(o: TipoConectorOpcion, n: TipoConectorOpcion) = o == n
        }
    }
}
