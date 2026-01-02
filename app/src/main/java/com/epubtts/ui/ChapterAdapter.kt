package com.epubtts.ui

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.epubtts.databinding.ItemChapterBinding
import com.epubtts.models.Chapter

/**
 * RecyclerView adapter for displaying chapters
 */
class ChapterAdapter(
    private val onChapterClick: (Chapter, Int) -> Unit
) : ListAdapter<Chapter, ChapterAdapter.ChapterViewHolder>(ChapterDiffCallback()) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ChapterViewHolder {
        val binding = ItemChapterBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return ChapterViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ChapterViewHolder, position: Int) {
        holder.bind(getItem(position), position)
    }

    inner class ChapterViewHolder(
        private val binding: ItemChapterBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(chapter: Chapter, position: Int) {
            binding.tvChapterTitle.text = chapter.title

            // Show preview of content (first 100 characters)
            val preview = chapter.content.take(100).trim()
            binding.tvChapterPreview.text = if (preview.length < chapter.content.length) {
                "$preview..."
            } else {
                preview
            }

            binding.root.setOnClickListener {
                onChapterClick(chapter, position)
            }
        }
    }

    private class ChapterDiffCallback : DiffUtil.ItemCallback<Chapter>() {
        override fun areItemsTheSame(oldItem: Chapter, newItem: Chapter): Boolean {
            return oldItem.index == newItem.index
        }

        override fun areContentsTheSame(oldItem: Chapter, newItem: Chapter): Boolean {
            return oldItem == newItem
        }
    }
}
