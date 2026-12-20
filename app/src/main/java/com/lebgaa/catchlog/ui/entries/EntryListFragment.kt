package com.lebgaa.catchlog.ui.entries

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import com.lebgaa.catchlog.CatchLogApplication
import com.lebgaa.catchlog.R
import com.lebgaa.catchlog.databinding.FragmentEntryListBinding
import com.lebgaa.catchlog.ui.common.ScreenState
import com.lebgaa.catchlog.ui.navigation.navigateSingleTop
import kotlinx.coroutines.launch

class EntryListFragment : Fragment() {

    private var _binding: FragmentEntryListBinding? = null
    private val binding get() = requireNotNull(_binding)
    private val tripId: String get() = requireArguments().getString(ARG_TRIP_ID).orEmpty()
    private val type: EntryType get() = parseEntryType(requireArguments().getString(ARG_ENTRY_TYPE))
    private val adapter = EntryAdapter(::openEditor)

    private val viewModel: EntryListViewModel by viewModels {
        val container = (requireContext().applicationContext as CatchLogApplication).container
        EntryListViewModel.factory(
            container.tripEntryRepository,
            container.tripRepository,
            container.businessRepository,
            container.membershipProvider,
            tripId,
            type,
        )
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentEntryListBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.toolbar.title = getString(titleRes(type))
        binding.toolbar.setNavigationOnClickListener { findNavController().navigateUp() }
        binding.entryList.layoutManager = LinearLayoutManager(requireContext())
        binding.entryList.adapter = adapter
        binding.addEntryButton.setText(addRes(type))
        binding.addEntryButton.setOnClickListener { openEditor(null) }
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.collect(::render)
            }
        }
    }

    private fun render(state: EntryListUiState) {
        adapter.submitList(state.items)
        binding.addEntryButton.isVisible = state.canEdit
        val screenState = when {
            state.isLoading -> ScreenState.Loading
            state.items.isEmpty() -> ScreenState.Empty
            else -> ScreenState.Content(Unit)
        }
        binding.entryList.isVisible = screenState is ScreenState.Content
        binding.entryStateView.render(screenState)
    }

    private fun openEditor(item: EntryListItem?) {
        findNavController().navigateSingleTop(
            R.id.entryEditorFragment,
            bundleOf(
                EntryEditorFragment.ARG_TRIP_ID to tripId,
                EntryEditorFragment.ARG_ENTRY_TYPE to type.name,
                EntryEditorFragment.ARG_ENTRY_ID to item?.id.orEmpty(),
            ),
        )
    }

    override fun onDestroyView() {
        binding.entryList.adapter = null
        super.onDestroyView()
        _binding = null
    }

    companion object {
        const val ARG_TRIP_ID = "tripId"
        const val ARG_ENTRY_TYPE = "entryType"
    }
}
