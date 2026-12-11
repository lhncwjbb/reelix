package com.reelix.app

import android.annotation.SuppressLint
import android.util.SparseArray
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import androidx.media3.ui.PlayerView
import androidx.recyclerview.widget.RecyclerView

class PageAdapter(
    private val loader: ImageLoader,
    private val thumbOf: (Video) -> String,
    private val onReady: (Int, PlayerView) -> Unit
) : RecyclerView.Adapter<PageAdapter.Holder>() {

    var items: List<Video> = emptyList()
        @SuppressLint("NotifyDataSetChanged")
        set(value) {
            field = value
            views.clear()
            posters.clear()
            notifyDataSetChanged()
        }

    val views = SparseArray<PlayerView>()
    val posters = SparseArray<ImageView>()

    inner class Holder(val root: View) : RecyclerView.ViewHolder(root) {
        val player: PlayerView = root.findViewById(R.id.playerView)
        val poster: ImageView = root.findViewById(R.id.poster)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_page, parent, false)
        return Holder(v)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val item = items[position]
        views.put(position, holder.player)
        posters.put(position, holder.poster)
        holder.poster.visibility = View.VISIBLE
        holder.poster.alpha = 1f
        holder.poster.setImageDrawable(null)
        loader.load(holder.poster, thumbOf(item))
        onReady(position, holder.player)
    }

    override fun onViewRecycled(holder: Holder) {
        for (i in views.size() - 1 downTo 0) {
            if (views.valueAt(i) === holder.player) {
                views.removeAt(i)
                posters.removeAt(i)
            }
        }
        holder.player.player = null
        super.onViewRecycled(holder)
    }

    fun posterOf(pos: Int): ImageView? = posters.get(pos)

    override fun getItemCount(): Int = items.size
}
