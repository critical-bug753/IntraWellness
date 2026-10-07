package com.intra.wellness.ui;

import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.card.MaterialCardView;
import com.intra.wellness.R;
import com.intra.wellness.models.ChatMessage;

import java.util.ArrayList;
import java.util.List;

final class ChatMessageAdapter extends RecyclerView.Adapter<ChatMessageAdapter.MessageViewHolder> {
    private final List<ChatMessage> messages = new ArrayList<>();

    @Override
    public int getItemViewType(int position) {
        return messages.get(position).getType();
    }

    @NonNull
    @Override
    public MessageViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View row = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_chat_message, parent, false);
        return new MessageViewHolder(row);
    }

    @Override
    public void onBindViewHolder(@NonNull MessageViewHolder holder, int position) {
        ChatMessage message = messages.get(position);
        boolean isUser = message.getType() == ChatMessage.TYPE_USER;

        LinearLayout.LayoutParams rowParams =
                (LinearLayout.LayoutParams) holder.bubble.getLayoutParams();
        rowParams.gravity = isUser ? Gravity.END : Gravity.START;
        holder.bubble.setLayoutParams(rowParams);

        int maxBubbleWidth = (int) (holder.itemView.getResources()
                .getDisplayMetrics().widthPixels * 0.82f);
        holder.messageText.setMaxWidth(maxBubbleWidth);
        holder.messageText.setText(message.getText());
        holder.messageText.setTextColor(ContextCompat.getColor(holder.itemView.getContext(),
                isUser ? R.color.intra_text_white : R.color.intra_text_body));
        holder.messageText.setAlpha(message.isPending() ? 0.7f : 1f);
        holder.bubble.setCardBackgroundColor(ContextCompat.getColor(holder.itemView.getContext(),
                isUser ? R.color.intra_primary : R.color.intra_card_bg));
    }

    @Override
    public int getItemCount() {
        return messages.size();
    }

    int add(ChatMessage message) {
        int position = messages.size();
        messages.add(message);
        notifyItemInserted(position);
        return position;
    }

    void replace(int position, ChatMessage message) {
        if (position < 0 || position >= messages.size()) return;
        messages.set(position, message);
        notifyItemChanged(position);
    }

    static final class MessageViewHolder extends RecyclerView.ViewHolder {
        final MaterialCardView bubble;
        final TextView messageText;

        MessageViewHolder(@NonNull View itemView) {
            super(itemView);
            bubble = itemView.findViewById(R.id.cardChatBubble);
            messageText = itemView.findViewById(R.id.tvChatMessageText);
        }
    }
}
