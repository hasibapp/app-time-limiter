package com.example.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.R
import com.example.databinding.ItemBackgroundAppBinding
import com.example.model.BackgroundAppItem

/**
 * RecyclerView adapter for the "Background Apps & Websites" bottom sheet, showing each
 * recent app or browser, optional visited domain tag, last active status, and Stop / App Info action.
 */
class BackgroundAppAdapter(
    private val onStopClick: (BackgroundAppItem) -> Unit
) : ListAdapter<BackgroundAppItem, BackgroundAppAdapter.BackgroundViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): BackgroundViewHolder {
        val binding = ItemBackgroundAppBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return BackgroundViewHolder(binding, onStopClick)
    }

    override fun onBindViewHolder(holder: BackgroundViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    class BackgroundViewHolder(
        private val binding: ItemBackgroundAppBinding,
        private val onStopClick: (BackgroundAppItem) -> Unit
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: BackgroundAppItem) {
            val context = binding.root.context
            binding.ivBgAppIcon.setImageDrawable(item.icon)
            binding.ivBgAppIcon.contentDescription =
                context.getString(R.string.app_icon_desc, item.appName)
            binding.tvBgAppName.text = item.appName

            val activityText = formatLastActive(context, item)
            binding.tvBgStatus.text = if (item.isBrowser) {
                if (item.lastActiveTimestampMillis <= 0L && item.detectedWebsite.isNullOrBlank()) {
                    context.getString(R.string.bg_status_browser_installed)
                } else {
                    context.getString(R.string.bg_status_browser_recent, activityText)
                }
            } else {
                activityText
            }

            if (!item.detectedWebsite.isNullOrBlank()) {
                binding.tvWebsiteTag.visibility = View.VISIBLE
                binding.tvWebsiteTag.text =
                    context.getString(R.string.bg_domain_prefix, item.detectedWebsite)
            } else {
                binding.tvWebsiteTag.visibility = View.GONE
            }

            binding.btnStopApp.setOnClickListener { onStopClick(item) }
        }

        private fun formatLastActive(
            context: android.content.Context,
            item: BackgroundAppItem
        ): String {
            if (item.isRunningProcess || item.lastActiveTimestampMillis <= 0L) {
                return if (item.isRunningProcess) {
                    context.getString(R.string.bg_status_active_now)
                } else {
                    context.getString(R.string.bg_status_browser_installed)
                }
            }
            val elapsedMs = (System.currentTimeMillis() - item.lastActiveTimestampMillis)
                .coerceAtLeast(0L)
            val minutes = (elapsedMs / 60_000L).toInt()
            return when {
                minutes < 2 -> context.getString(R.string.bg_status_active_now)
                minutes < 60 -> context.getString(R.string.bg_status_minutes_ago, minutes)
                else -> context.getString(R.string.bg_status_hours_ago, minutes / 60)
            }
        }
    }

    private object DiffCallback : DiffUtil.ItemCallback<BackgroundAppItem>() {
        override fun areItemsTheSame(oldItem: BackgroundAppItem, newItem: BackgroundAppItem): Boolean {
            return oldItem.packageName == newItem.packageName
        }

        override fun areContentsTheSame(oldItem: BackgroundAppItem, newItem: BackgroundAppItem): Boolean {
            return oldItem.packageName == newItem.packageName &&
                oldItem.appName == newItem.appName &&
                oldItem.isBrowser == newItem.isBrowser &&
                oldItem.isRunningProcess == newItem.isRunningProcess &&
                oldItem.lastActiveTimestampMillis == newItem.lastActiveTimestampMillis &&
                oldItem.detectedWebsite == newItem.detectedWebsite
        }
    }
}
