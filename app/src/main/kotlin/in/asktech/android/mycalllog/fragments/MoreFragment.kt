package `in`.asktech.android.mycalllog.fragments

import android.content.Context
import android.util.AttributeSet
import org.fossify.commons.extensions.applyColorFilter
import org.fossify.commons.extensions.launchMoreAppsFromUsIntent
import org.fossify.commons.extensions.toast
import org.fossify.commons.views.MyRecyclerView
import org.fossify.phone.R
import org.fossify.phone.activities.MainActivity
import org.fossify.phone.databinding.FragmentMoreBinding
import org.fossify.phone.fragments.MyViewPagerFragment

class MoreFragment(context: Context, attributeSet: AttributeSet) :
    MyViewPagerFragment<MoreFragment.MoreInnerBinding>(context, attributeSet) {

    private lateinit var binding: FragmentMoreBinding

    override fun onFinishInflate() {
        super.onFinishInflate()
        binding = FragmentMoreBinding.bind(this)
        innerBinding = MoreInnerBinding(binding)

        binding.moreItemSettings.setOnClickListener {
            (activity as? MainActivity)?.launchSettings()
        }

        binding.moreItemAbout.setOnClickListener {
            (activity as? MainActivity)?.launchAbout()
        }

        binding.moreItemMoreApps.setOnClickListener {
            activity?.launchMoreAppsFromUsIntent()
        }

        binding.moreItemInsights.setOnClickListener {
            (activity as? MainActivity)?.toast(R.string.lbl_insights)
        }
    }

    override fun setupFragment() {}

    override fun setupColors(textColor: Int, primaryColor: Int, properPrimaryColor: Int) {
        binding.moreGeneralSectionLabel.setTextColor(properPrimaryColor)

        binding.moreItemSettingsIcon.applyColorFilter(properPrimaryColor)
        binding.moreItemSettingsLabel.setTextColor(textColor)

        binding.moreItemAboutIcon.applyColorFilter(properPrimaryColor)
        binding.moreItemAboutLabel.setTextColor(textColor)

        binding.moreItemMoreAppsIcon.applyColorFilter(properPrimaryColor)
        binding.moreItemMoreAppsLabel.setTextColor(textColor)

        binding.moreItemInsightsIcon.applyColorFilter(properPrimaryColor)
        binding.moreItemInsightsLabel.setTextColor(textColor)
    }

    override fun onSearchClosed() {}

    override fun onSearchQueryChanged(text: String) {}

    class MoreInnerBinding(val binding: FragmentMoreBinding) : InnerBinding {
        override val fragmentList: MyRecyclerView? = null
        override val recentsList: MyRecyclerView? = null
    }
}
