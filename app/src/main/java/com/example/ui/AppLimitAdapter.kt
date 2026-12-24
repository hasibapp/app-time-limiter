package com.example.ui

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.R
import com.example.databinding.ItemAppLimitBinding
import com.example.model.AppLimitItem
import com.example.util.UsageTracker
import com.google.android.material.color.MaterialColors

/**
 * RecyclerView adapter displaying installed apps with their icon, today's usage time,
 * configured daily limit badge, and progress bar.
 */
class AppLimitAdapter(
    private val onAppClick: (AppLimitItem) -> Unit
) : ListAdapter<AppLimitItem, AppLimitAdapter.AppViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): AppViewHolder {
        val binding = ItemAppLimitBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return AppViewHolder(binding, onAppClick)
    }

    override fun onBindViewHolder(holder: AppViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    class AppViewHolder(
        private val binding: ItemAppLimitBinding,
        private val onAppClick: (AppLimitItem) -> Unit
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: AppLimitItem) {
            val context = binding.root.context
            binding.ivAppIcon.setImageDrawable(item.icon)
            binding.ivAppIcon.contentDescription =
                context.getString(R.string.app_icon_desc, item.appName)

            binding.tvAppName.text = item.appName
            binding.tvPackageName.text = item.packageName

            val formattedUsage = UsageTracker.formatMinutes(context, item.usageMinutesToday)
            binding.tvUsageToday.text = context.getString(R.string.usage_today_format, formattedUsage)

            if (item.hasLimit) {
                val formattedLimit = UsageTracker.formatMinutes(context, item.limitMinutes)
                binding.progressUsage.visibility = View.VISIBLE
                binding.progressUsage.setProgressCompat(item.usageProgressPercent, false)

                if (item.isLimitReached) {
                    binding.tvLimitBadge.text =
                        context.getString(R.string.limit_reached_format, formattedLimit)
                    binding.tvLimitBadge.setTextColor(
                        ContextCompat.getColor(context, R.color.status_denied_fg)
                    )
                    binding.tvLimitBadge.backgroundTintList = ColorStateList.valueOf(
                        ContextCompat.getColor(context, R.color.status_denied_bg)
                    )
                    binding.progressUsage.setIndicatorColor(
                        ContextCompat.getColor(context, R.color.md_theme_error)
                    )
                } else {
                    binding.tvLimitBadge.text =
                        context.getString(R.string.limit_set_format, formattedLimit)
                    val primaryContainer = MaterialColors.getColor(
                        binding.root,
                        com.google.android.material.R.attr.colorPrimaryContainer
                    )
                    val onPrimaryContainer = MaterialColors.getColor(
                        binding.root,
                        com.google.android.material.R.attr.colorOnPrimaryContainer
                    )
                    val primary = MaterialColors.getColor(
                        binding.root,
                        androidx.appcompat.R.attr.colorPrimary
                    )
                    binding.tvLimitBadge.setTextColor(onPrimaryContainer)
                    binding.tvLimitBadge.backgroundTintList = ColorStateList.valueOf(primaryContainer)
                    binding.progressUsage.setIndicatorColor(primary)
                }
            } else {
                binding.progressUsage.visibility = View.GONE
                binding.tvLimitBadge.text = context.getString(R.string.no_limit)
                val surfaceVariant = MaterialColors.getColor(
                    binding.root,
                    com.google.android.material.R.attr.colorSurfaceVariant
                )
                val onSurfaceVariant = MaterialColors.getColor(
                    binding.root,
                    com.google.android.material.R.attr.colorOnSurfaceVariant
                )
                binding.tvLimitBadge.setTextColor(onSurfaceVariant)
                binding.tvLimitBadge.backgroundTintList = ColorStateList.valueOf(surfaceVariant)
            }

            binding.cardAppItem.setOnClickListener { onAppClick(item) }
        }
    }

    private object DiffCallback : DiffUtil.ItemCallback<AppLimitItem>() {
        override fun areItemsTheSame(oldItem: AppLimitItem, newItem: AppLimitItem): Boolean {
            return oldItem.packageName == newItem.packageName
        }

        override fun areContentsTheSame(oldItem: AppLimitItem, newItem: AppLimitItem): Boolean {
            return oldItem.packageName == newItem.packageName &&
                oldItem.appName == newItem.appName &&
                oldItem.usageMinutesToday == newItem.usageMinutesToday &&
                oldItem.limitMinutes == newItem.limitMinutes
        }
    }
}
