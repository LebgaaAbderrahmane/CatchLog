package com.lebgaa.catchlog.ui.business

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.google.android.material.snackbar.Snackbar
import com.lebgaa.catchlog.CatchLogApplication
import com.lebgaa.catchlog.R
import com.lebgaa.catchlog.databinding.FragmentOwnerInviteBinding
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

class OwnerInviteFragment : Fragment() {

    private var _binding: FragmentOwnerInviteBinding? = null
    private val binding get() = requireNotNull(_binding)

    private val viewModel: OwnerInviteViewModel by viewModels {
        OwnerInviteViewModel.factory(
            (requireContext().applicationContext as CatchLogApplication)
                .container.businessRepository,
        )
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentOwnerInviteBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.toolbar.setNavigationOnClickListener { findNavController().navigateUp() }
        binding.generateButton.setOnClickListener { viewModel.generateInvite() }
        binding.copyButton.setOnClickListener {
            val code = viewModel.state.value.invite?.code ?: return@setOnClickListener
            copyCode(code)
        }
        binding.shareButton.setOnClickListener {
            val code = viewModel.state.value.invite?.code ?: return@setOnClickListener
            shareCode(code)
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.collect(::render)
            }
        }
    }

    private fun render(state: OwnerInviteUiState) {
        binding.businessSummary.text = getString(
            R.string.business_summary,
            state.businessName,
            state.currencyCode,
        )
        binding.generateButton.isEnabled = !state.isGenerating
        binding.generateButton.setText(
            if (state.isGenerating) R.string.invite_generating else R.string.invite_generate,
        )
        binding.generateProgress.isVisible = state.isGenerating

        binding.inviteError.isVisible = state.errorRes != null
        state.errorRes?.let { binding.inviteError.setText(it) }

        val invite = state.invite
        binding.inviteResultContainer.isVisible = invite != null
        if (invite != null) {
            binding.inviteCode.text = invite.code
            val formatted = EXPIRY_FORMAT.format(
                Instant.ofEpochMilli(invite.expiresAt).atOffset(ZoneOffset.UTC),
            )
            binding.inviteExpiry.text = getString(R.string.invite_expires_at, formatted)
        }
    }

    private fun copyCode(code: String) {
        val clipboard = requireContext().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(getString(R.string.invite_code_label), code))
        Snackbar.make(binding.root, R.string.invite_copied, Snackbar.LENGTH_SHORT).show()
    }

    private fun shareCode(code: String) {
        val share = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, getString(R.string.invite_share_text, code))
        }
        try {
            startActivity(Intent.createChooser(share, getString(R.string.invite_share)))
        } catch (_: ActivityNotFoundException) {
            Snackbar.make(binding.root, R.string.invite_share_unavailable, Snackbar.LENGTH_SHORT).show()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private val EXPIRY_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
    }
}
