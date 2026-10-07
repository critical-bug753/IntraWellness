package com.intra.wellness.ui;

import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import androidx.core.content.ContextCompat;

import com.google.android.material.card.MaterialCardView;
import com.intra.wellness.R;
import com.intra.wellness.models.ChatMessage;

import java.util.ArrayList;
import java.util.List;

final class ChatMessageAdapter extends RecyclerView.Adapter<ChatMessageAdapter.MessageViewHolder> {
    private final List<ChatMessage> messages = new ArrayList<>();

    @Override
    public int getItemViewType(int position) { return messages.get(position).getType(); }

    @NonNull
    @Override
    public MessageViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View row = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_chat_message, parent, false);
        return new MessageViewHolder(row);
    }

    @Override
    public void onBindViewHolder(@NonNull MessageViewHolder holder, int position) {
        ChatMessage message = messages.get(position);
        boolean isUser = message.getType() == ChatMessage.TYPE_USER;
        LinearLayout.LayoutParams rowParams = (LinearLayout.LayoutParams) holder.bubble.getLayoutParams();
        rowParams.gravity = isUser ? Gravity.END : Gravity.START;
        holder.bubble.setLayoutParams(rowParams);
        int maxBubbleWidth = (int) (holder.itemView.getResources().getDisplayMetrics().widthPixels * 0.82f);
        holder.tvProblem.setMaxWidth(maxBubbleWidth);
        holder.tvSolution.setMaxWidth(maxBubbleWidth);
        holder.tvBody.setMaxWidth(maxBubbleWidth);
        holder.bubble.setCardBackgroundColor(ContextCompat.getColor(holder.itemView.getContext(),
                isUser ? R.color.intra_primary : R.color.intra_card_bg));
        holder.tvRole.setText(isUser ? "You" : "Intra guide");
        holder.tvRole.setTextColor(ContextCompat.getColor(holder.itemView.getContext(),
                isUser ? R.color.intra_text_white : R.color.intra_primary));
        holder.tvProblem.setText(message.getProblem() == null ? "" : message.getProblem());
        holder.tvSolution.setText(message.getSolution() == null ? "" : message.getSolution());
        holder.tvProblemLabel.setVisibility(!isUser && !message.isPending() ? View.VISIBLE : View.GONE);
        holder.tvProblem.setVisibility(message.getProblem() == null ? View.GONE : View.VISIBLE);
        holder.tvSolutionLabel.setVisibility(!isUser ? View.VISIBLE : View.GONE);
        holder.tvSolution.setVisibility(message.getSolution() == null ? View.GONE : View.VISIBLE);
        holder.tvSolutionLabel.setText(message.isPending() ? "Intra is thinking" : "Solution");
        holder.tvBody.setVisibility(isUser ? View.VISIBLE : View.GONE);
        holder.tvBody.setText(isUser && message.getProblem() != null ? message.getProblem() : "");
        holder.tvProblem.setVisibility(isUser ? View.GONE : holder.tvProblem.getVisibility());
        holder.tvBody.setTextColor(ContextCompat.getColor(holder.itemView.getContext(),
                isUser ? R.color.intra_text_white : R.color.intra_text_body));
        holder.tvProblem.setTextColor(ContextCompat.getColor(holder.itemView.getContext(), R.color.intra_text_headline));
        holder.tvSolution.setTextColor(ContextCompat.getColor(holder.itemView.getContext(), R.color.intra_text_body));
    }

    @Override
    public int getItemCount() { return messages.size(); }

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
        final TextView tvRole, tvProblemLabel, tvProblem, tvSolutionLabel, tvSolution, tvBody;

        MessageViewHolder(@NonNull View itemView) {
            super(itemView);
            bubble = itemView.findViewById(R.id.cardChatBubble);
            tvRole = itemView.findViewById(R.id.tvChatRole);
            tvProblemLabel = itemView.findViewById(R.id.tvChatProblemLabel);
            tvProblem = itemView.findViewById(R.id.tvChatProblem);
            tvSolutionLabel = itemView.findViewById(R.id.tvChatSolutionLabel);
            tvSolution = itemView.findViewById(R.id.tvChatSolution);
            tvBody = itemView.findViewById(R.id.tvChatUserBody);
        }
    }
}
