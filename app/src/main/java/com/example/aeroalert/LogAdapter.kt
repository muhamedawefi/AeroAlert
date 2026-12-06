package com.example.aeroalert

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.aeroalert.databinding.ItemTelemetryBinding

class LogAdapter(private val onClick: (TelemetryLog) -> Unit) :
    ListAdapter<TelemetryLog, LogAdapter.VH>(Diff) {

    class VH(val b: ItemTelemetryBinding) : RecyclerView.ViewHolder(b.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        VH(ItemTelemetryBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: VH, position: Int) {
        val log = getItem(position)
        val ctx = holder.itemView.context
        val critical = log.severity == Severity.CRITICAL

        holder.b.tvTitle.text = log.title
        holder.b.tvSeverity.text = log.severity.name
        holder.b.tvTime.text = log.timestamp

        holder.b.tvSeverity.setTextColor(
            ContextCompat.getColor(ctx, if (critical) R.color.alert else R.color.ok)
        )
        holder.b.tvTitle.setTextColor(
            ContextCompat.getColor(ctx, if (critical) R.color.alert else R.color.text_primary)
        )
        holder.itemView.setOnClickListener { onClick(log) }
    }

    private object Diff : DiffUtil.ItemCallback<TelemetryLog>() {
        override fun areItemsTheSame(a: TelemetryLog, b: TelemetryLog) = a.id == b.id
        override fun areContentsTheSame(a: TelemetryLog, b: TelemetryLog) = a == b
    }
}