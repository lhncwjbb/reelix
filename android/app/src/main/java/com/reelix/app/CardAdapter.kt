package com.reelix.app

import android.annotation.SuppressLint
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class CardAdapter(
    private val loader: ImageLoader,
    private val thumbOf: (Video) -> String,
    private val onClick: (Int, Video) -> Unit
) : RecyclerView.Adapter<CardAdapter.H>() {

    var items: List<Video> = emptyList()
        @SuppressLint("NotifyDataSetChanged")
        set(value) {
            field = value
            notifyDataSetChanged()
        }

    class H(root: View) : RecyclerView.ViewHolder(root) {
        val cover: ImageView = root.findViewById(R.id.cover)
        val name: TextView = root.findViewById(R.id.name)
        val fav: ImageView = root.findViewById(R.id.favMark)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): H {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_card, parent, false)
        return H(v)
    }

    override fun onBindViewHolder(holder: H, position: Int) {
        val item = items[position]
        holder.name.text = item.name
        holder.fav.visibility = if (item.fav) View.VISIBLE else View.GONE
        holder.cover.setImageDrawable(null)
        loader.load(holder.cover, thumbOf(item))
        holder.itemView.setOnClickListener { onClick(position, item) }
    }

    override fun getItemCount(): Int = items.size
}
