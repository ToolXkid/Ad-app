package com.example

import android.app.Activity
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import com.example.ui.theme.MyApplicationTheme
import java.net.URLEncoder
import kotlin.random.Random
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// Screen enum for tab navigation
enum class Screen {
  GENERATOR,
  EARN
}

// Data class representing historical creations
data class GeneratedImage(
  val prompt: String,
  val url: String,
  val timestamp: Long = System.currentTimeMillis()
)

class MainActivity : ComponentActivity() {

  private var rewardedAd: RewardedAd? = null
  private var isAdLoading = false

  // State elements observable by Compose
  private var points by mutableStateOf(0)
  private var isPremium by mutableStateOf(false)
  private var currentImageUrl by mutableStateOf<String?>(null)
  private var isGenerating by mutableStateOf(false)
  private val generatedHistory = mutableStateListOf<GeneratedImage>()

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()

    // Initialize Mobile Ads SDK
    MobileAds.initialize(this) { _ -> }

    // Load points and premium state from preferences
    val sharedPref = getSharedPreferences("ad_reward_prefs", MODE_PRIVATE)
    points = sharedPref.getInt("user_points", 0)
    isPremium = sharedPref.getBoolean("is_premium", false)

    setContent {
      MyApplicationTheme {
        var activeScreen by remember { mutableStateOf(Screen.GENERATOR) }
        var promptText by remember { mutableStateOf("") }
        var currentLoadingMessage by remember { mutableStateOf("Tapping into neural networks...") }

        // Periodically rotate loading message when generation is active
        LaunchedEffect(isGenerating) {
          if (isGenerating) {
            val messages = listOf(
              "Tapping into neural networks...",
              "Stretching primary colors on canvas...",
              "Mixing golden digital pixels...",
              "Shaping atmospheric textures...",
              "Polishing light and reflections...",
              "Injecting creative sparks..."
            )
            var index = 0
            while (isGenerating) {
              currentLoadingMessage = messages[index % messages.size]
              delay(1300)
              index++
            }
          }
        }

        Scaffold(
          modifier = Modifier.fillMaxSize(),
          containerColor = Color(0xFFFAFAFA),
          bottomBar = {
            NavigationBar(
              containerColor = Color.White,
              tonalElevation = 8.dp
            ) {
              NavigationBarItem(
                selected = activeScreen == Screen.GENERATOR,
                onClick = { activeScreen = Screen.GENERATOR },
                icon = {
                  Icon(
                    imageVector = Icons.Filled.Edit,
                    contentDescription = "Generator Screen"
                  )
                },
                label = { Text("AI Creator") },
                colors = NavigationBarItemDefaults.colors(
                  selectedIconColor = Color(0xFF1B5E20),
                  selectedTextColor = Color(0xFF1B5E20),
                  indicatorColor = Color(0xFFE8F5E9)
                )
              )
              NavigationBarItem(
                selected = activeScreen == Screen.EARN,
                onClick = { activeScreen = Screen.EARN },
                icon = {
                  BadgedBox(
                    badge = {
                      if (points > 0 && !isPremium) {
                        Badge(
                          containerColor = Color(0xFFFBC02D),
                          contentColor = Color.Black
                        ) {
                          Text(points.toString())
                        }
                      }
                    }
                  ) {
                    Icon(
                      imageVector = Icons.Filled.PlayArrow,
                      contentDescription = "Earn Screen"
                    )
                  }
                },
                label = { Text("Earn Points") },
                colors = NavigationBarItemDefaults.colors(
                  selectedIconColor = Color(0xFF1B5E20),
                  selectedTextColor = Color(0xFF1B5E20),
                  indicatorColor = Color(0xFFE8F5E9)
                )
              )
            }
          }
        ) { innerPadding ->
          Column(
            modifier = Modifier
              .fillMaxSize()
              .padding(innerPadding)
          ) {
            // Elegant Visual Header
            AppHeader(
              points = points,
              isPremium = isPremium,
              onTogglePremium = {
                togglePremiumStatus()
              },
              onDirectToEarn = {
                activeScreen = Screen.EARN
              }
            )

            // Switch Screen Views
            AnimatedContent(
              targetState = activeScreen,
              transitionSpec = {
                fadeIn() togetherWith fadeOut()
              },
              label = "ScreenTransition"
            ) { screen ->
              when (screen) {
                Screen.GENERATOR -> {
                  GeneratorScreen(
                    promptText = promptText,
                    onPromptChange = { promptText = it },
                    isPremium = isPremium,
                    points = points,
                    isGenerating = isGenerating,
                    currentImageUrl = currentImageUrl,
                    currentLoadingMessage = currentLoadingMessage,
                    history = generatedHistory,
                    onHistoryItemClick = { historyItem ->
                      currentImageUrl = historyItem.url
                      promptText = historyItem.prompt
                    },
                    onGenerateClick = {
                      handleGeneration(promptText)
                    },
                    onDirectToEarnClick = {
                      activeScreen = Screen.EARN
                    }
                  )
                }
                Screen.EARN -> {
                  AdRewardScreen(
                    points = points,
                    isPremium = isPremium,
                    onWatchAdClick = {
                      handleWatchAd()
                    },
                    onTogglePremium = {
                      togglePremiumStatus()
                    }
                  )
                }
              }
            }
          }
        }
      }
    }
  }

  // Handle premium upgrade/downgrade simulation
  private fun togglePremiumStatus() {
    val newPremium = !isPremium
    isPremium = newPremium
    val sharedPref = getSharedPreferences("ad_reward_prefs", MODE_PRIVATE)
    sharedPref.edit().putBoolean("is_premium", newPremium).apply()

    if (newPremium) {
      Toast.makeText(this, "Premium Unlocked! Images are now FREE & UNLIMITED!", Toast.LENGTH_LONG).show()
    } else {
      Toast.makeText(this, "Premium Disabled. Generating now costs 1 point.", Toast.LENGTH_LONG).show()
    }
  }

  // Request & play AdMob rewarded ad
  private fun handleWatchAd() {
    if (isAdLoading) {
      Toast.makeText(this, "Ad is already loading...", Toast.LENGTH_SHORT).show()
      return
    }

    Toast.makeText(this, "Ad loading...", Toast.LENGTH_SHORT).show()
    isAdLoading = true

    val adRequest = AdRequest.Builder().build()
    // Standard test rewarded ad ID provided by Google AdMob
    val testAdUnitId = "ca-app-pub-3940256099942544/5224354917"

    RewardedAd.load(
      this,
      testAdUnitId,
      adRequest,
      object : RewardedAdLoadCallback() {
        override fun onAdFailedToLoad(adError: LoadAdError) {
          isAdLoading = false
          rewardedAd = null
          Toast.makeText(this@MainActivity, "Ad failed to load. Please try again.", Toast.LENGTH_SHORT).show()
        }

        override fun onAdLoaded(ad: RewardedAd) {
          isAdLoading = false
          rewardedAd = ad

          ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
              rewardedAd = null
            }

            override fun onAdFailedToShowFullScreenContent(adError: AdError) {
              rewardedAd = null
              Toast.makeText(this@MainActivity, "Failed to play ad.", Toast.LENGTH_SHORT).show()
            }
          }

          showAd()
        }
      }
    )
  }

  private fun showAd() {
    rewardedAd?.let { ad ->
      ad.show(this) { _ ->
        val newPoints = points + 1
        points = newPoints
        val sharedPref = getSharedPreferences("ad_reward_prefs", MODE_PRIVATE)
        sharedPref.edit().putInt("user_points", newPoints).apply()
        Toast.makeText(this, "Reward earned! +1 Point", Toast.LENGTH_SHORT).show()
      }
    } ?: run {
      Toast.makeText(this, "Ad is not ready yet.", Toast.LENGTH_SHORT).show()
    }
  }

  // Handle logic for image generation and point checking
  private fun handleGeneration(prompt: String) {
    if (prompt.trim().isEmpty()) {
      Toast.makeText(this, "Please enter an art prompt first!", Toast.LENGTH_SHORT).show()
      return
    }

    // Direct points or premium logic check
    if (!isPremium && points <= 0) {
      // Show warning and alert user to watch ads
      Toast.makeText(this, "Out of points! Watch an ad to get 1 point instantly.", Toast.LENGTH_LONG).show()
      return
    }

    // Deduct points if user is not premium
    if (!isPremium) {
      val newPoints = points - 1
      points = newPoints
      val sharedPref = getSharedPreferences("ad_reward_prefs", MODE_PRIVATE)
      sharedPref.edit().putInt("user_points", newPoints).apply()
    }

    isGenerating = true
    currentImageUrl = null

    // Run custom generation callback inside coroutine
    lifecycleScope.launch {
      try {
        // Yield 2.5 seconds to build a beautiful suspense loader
        delay(2600)

        val encoded = URLEncoder.encode(prompt, "UTF-8")
        val randomSeed = Random.nextInt(1, 100000000)
        val generatedUrl = "https://image.pollinations.ai/p/$encoded?width=1024&height=1024&seed=$randomSeed&nologo=true"

        currentImageUrl = generatedUrl

        // Insert into history list so users can view it again
        val newItem = GeneratedImage(prompt = prompt, url = generatedUrl)
        generatedHistory.add(0, newItem)
        if (generatedHistory.size > 8) {
          generatedHistory.removeLast()
        }

        Toast.makeText(this@MainActivity, "Universe manifested! Card loaded.", Toast.LENGTH_SHORT).show()
      } catch (e: Exception) {
        Toast.makeText(this@MainActivity, "Generation error occurred.", Toast.LENGTH_SHORT).show()
      } finally {
        isGenerating = false
      }
    }
  }
}

// Custom design components - Header
@Composable
fun AppHeader(
  points: Int,
  isPremium: Boolean,
  onTogglePremium: () -> Unit,
  onDirectToEarn: () -> Unit
) {
  Card(
    modifier = Modifier
      .fillMaxWidth()
      .padding(bottom = 2.dp),
    shape = RoundedCornerShape(0.dp),
    colors = CardDefaults.cardColors(containerColor = Color.White),
    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
  ) {
    Row(
      modifier = Modifier
        .statusBarsPadding()
        .padding(horizontal = 16.dp, vertical = 12.dp)
        .fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween
    ) {
      Column {
        Text(
          text = "Ad-Pix AI",
          color = Color(0xFF1B5E20),
          fontSize = 22.sp,
          fontWeight = FontWeight.Bold
        )
        Text(
          text = "Generate Art with Rewards",
          color = Color.Gray,
          fontSize = 11.sp
        )
      }

      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        // Interactive Points display chip
        Row(
          modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(if (isPremium) Color(0xFFFFF9C4) else Color(0xFFE8F5E9))
            .clickable { onDirectToEarn() }
            .padding(horizontal = 12.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Icon(
            imageVector = Icons.Filled.Star,
            contentDescription = "Points Badge Star",
            tint = Color(0xFFFBC02D),
            modifier = Modifier.size(16.dp)
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text(
            text = if (isPremium) "PREMIUM" else "$points PTS",
            color = if (isPremium) Color(0xFFE65100) else Color(0xFF1B5E20),
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
          )
        }

        // Quick Simulated Premium Status
        IconButton(
          onClick = onTogglePremium,
          modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(if (isPremium) Color(0xFF1B5E20) else Color(0xFFECEFF1))
        ) {
          Icon(
            imageVector = if (isPremium) Icons.Filled.Check else Icons.Filled.Settings,
            contentDescription = "Toggle Premium Status Symbol",
            tint = if (isPremium) Color.White else Color.DarkGray,
            modifier = Modifier.size(18.dp)
          )
        }
      }
    }
  }
}

// Complete implementation of AI Art Generator Board
@Composable
fun GeneratorScreen(
  promptText: String,
  onPromptChange: (String) -> Unit,
  isPremium: Boolean,
  points: Int,
  isGenerating: Boolean,
  currentImageUrl: String?,
  currentLoadingMessage: String,
  history: List<GeneratedImage>,
  onHistoryItemClick: (GeneratedImage) -> Unit,
  onGenerateClick: () -> Unit,
  onDirectToEarnClick: () -> Unit
) {
  val scrollState = rememberScrollState()

  Column(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(scrollState)
      .background(Color(0xFFF7F9F6))
      .padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp)
  ) {

    // Art Studio Panel Header Card
    Card(
      modifier = Modifier.fillMaxWidth(),
      shape = RoundedCornerShape(16.dp),
      colors = CardDefaults.cardColors(containerColor = Color.White),
      border = BorderStroke(1.dp, Color(0xFFE2E8F0))
    ) {
      Column(
        modifier = Modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        Text(
          text = "Art manifest generator",
          color = Color(0xFF1E293B),
          fontSize = 18.sp,
          fontWeight = FontWeight.Bold
        )

        // Custom text field rounded container
        OutlinedTextField(
          value = promptText,
          onValueChange = onPromptChange,
          placeholder = { Text("A highly detailed prompt of your imagination...") },
          modifier = Modifier
            .fillMaxWidth()
            .testTag("prompt_input_field"),
          shape = RoundedCornerShape(12.dp),
          colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Color(0xFF4CAF50),
            unfocusedBorderColor = Color(0xFFCBD5E1)
          ),
          maxLines = 4,
          keyboardOptions = KeyboardOptions.Default.copy(
            imeAction = ImeAction.Done
          )
        )

        // Inspiration Suggestion Chips section
        Text(
          text = "Quick Inspirations:",
          color = Color.Gray,
          fontSize = 12.sp,
          fontWeight = FontWeight.Medium
        )

        val quickPrompts = listOf(
          "🌌 Neon Cyber City",
          "🐱 Cyberpunk Cat astronaut",
          "🐉 Majestic Golden Dragon",
          "🏜️ Surreal Desert Castle"
        )

        LazyRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxWidth()
        ) {
          items(quickPrompts) { tag ->
            Card(
              shape = RoundedCornerShape(30.dp),
              border = BorderStroke(1.dp, Color(0xFFE8F5E9)),
              colors = CardDefaults.cardColors(
                containerColor = if (promptText == tag.substring(2)) Color(0xFFE8F5E9) else Color(0xFFF1F5F9)
              ),
              modifier = Modifier.clickable {
                onPromptChange(tag.substring(2))
              }
            ) {
              Text(
                text = tag,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = if (promptText == tag.substring(2)) Color(0xFF1B5E20) else Color(0xFF475569)
              )
            }
          }
        }

        Spacer(modifier = Modifier.height(4.dp))

        // Activation Generate Button
        Button(
          onClick = {
            if (!isPremium && points <= 0) {
              // Direct warning check
            }
            onGenerateClick()
          },
          modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .testTag("generate_art_button"),
          shape = RoundedCornerShape(12.dp),
          colors = ButtonDefaults.buttonColors(
            containerColor = Color(0xFF4CAF50),
            disabledContainerColor = Color(0xFFCBD5E1)
          ),
          enabled = !isGenerating && promptText.isNotEmpty()
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
          ) {
            Icon(
              imageVector = Icons.Filled.Star,
              contentDescription = "Generate Art Icon",
              tint = if (isPremium) Color(0xFFFFF59D) else Color.White,
              modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = if (isPremium) "Generate Art (Premium - Free)" else "Generate Art (Costs 1 Point)",
              fontSize = 16.sp,
              fontWeight = FontWeight.Bold,
              color = Color.White
            )
          }
        }

        // Direct Out of Points warning box if points = 0 and not premium
        if (!isPremium && points <= 0) {
          Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color(0xFFFFEBEE)),
            shape = RoundedCornerShape(10.dp)
          ) {
            Row(
              modifier = Modifier
                .padding(12.dp)
                .fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "0 Points Balance",
                  color = Color(0xFFC62828),
                  fontSize = 13.sp,
                  fontWeight = FontWeight.Bold
                )
                Text(
                  text = "Non-premium users require 1 point to manifest graphics.",
                  color = Color(0xFFD32F2F),
                  fontSize = 11.sp
                )
              }
              Button(
                onClick = onDirectToEarnClick,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFC62828)),
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
              ) {
                Text("Get Points", fontSize = 11.sp, color = Color.White)
              }
            }
          }
        }
      }
    }

    // Active Generation Result Canvas
    Text(
      text = "Active Canvas",
      color = Color(0xFF475569),
      fontSize = 14.sp,
      fontWeight = FontWeight.Bold,
      modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
    )

    Card(
      modifier = Modifier
        .fillMaxWidth()
        .height(340.dp),
      shape = RoundedCornerShape(20.dp),
      colors = CardDefaults.cardColors(containerColor = Color.White),
      elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
      border = BorderStroke(1.dp, Color(0xFFE2E8F0))
    ) {
      Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
      ) {
        if (isGenerating) {
          // Dynamic beautiful loading display
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(24.dp)
          ) {
            CircularProgressIndicator(
              color = Color(0xFF4CAF50),
              strokeWidth = 4.dp,
              modifier = Modifier.size(48.dp)
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
              text = currentLoadingMessage,
              color = Color(0xFF1E293B),
              fontSize = 15.sp,
              fontWeight = FontWeight.Medium,
              textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
              text = "This will take about 2 seconds",
              color = Color.Gray,
              fontSize = 11.sp,
              textAlign = TextAlign.Center
            )
          }
        } else if (currentImageUrl != null) {
          Box(modifier = Modifier.fillMaxSize()) {
            // Live loaded Coil image
            AsyncImage(
              model = ImageRequest.Builder(LocalContext.current)
                .data(currentImageUrl)
                .crossfade(true)
                .build(),
              contentDescription = "Manifested Masterpiece Artwork Preview",
              modifier = Modifier.fillMaxSize(),
              contentScale = ContentScale.Crop
            )

            // Prompt Badge overlay at the bottom
            Box(
              modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                  Brush.verticalGradient(
                    colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.8f))
                  )
                )
                .padding(16.dp)
            ) {
              Column {
                Text(
                  text = "MANIFESTED ART",
                  color = Color(0xFFFFF59D),
                  fontSize = 10.sp,
                  fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                  text = promptText,
                  color = Color.White,
                  fontSize = 14.sp,
                  fontWeight = FontWeight.SemiBold,
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis
                )
              }
            }
          }
        } else {
          // Absolute empty canvas state
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(32.dp)
          ) {
            Icon(
              imageVector = Icons.Filled.Info,
              contentDescription = "Empty Prompt Icon",
              tint = Color(0xFFC8E6C9),
              modifier = Modifier.size(64.dp)
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
              text = "Your Canvas Is Clean",
              color = Color(0xFF1E293B),
              fontSize = 16.sp,
              fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              text = "Input a beautiful prompt phrase above, hit manifest, and watch the artwork load instantly!",
              color = Color.Gray,
              fontSize = 12.sp,
              textAlign = TextAlign.Center,
              lineHeight = 18.sp
            )
          }
        }
      }
    }

    // Historical image gallery
    if (history.isNotEmpty()) {
      Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(top = 8.dp)
      ) {
        Text(
          text = "Your Magic Gallery (${history.size})",
          color = Color(0xFF475569),
          fontSize = 14.sp,
          fontWeight = FontWeight.Bold
        )

        LazyRow(
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier.fillMaxWidth()
        ) {
          items(history) { historyItem ->
            Card(
              modifier = Modifier
                .width(100.dp)
                .height(100.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable { onHistoryItemClick(historyItem) },
              border = BorderStroke(
                width = if (currentImageUrl == historyItem.url) 2.dp else 0.dp,
                color = if (currentImageUrl == historyItem.url) Color(0xFF4CAF50) else Color.Transparent
              )
            ) {
              Box(modifier = Modifier.fillMaxSize()) {
                AsyncImage(
                  model = ImageRequest.Builder(LocalContext.current)
                    .data(historyItem.url)
                    .crossfade(true)
                    .build(),
                  contentDescription = "Historical thumbnail",
                  modifier = Modifier.fillMaxSize(),
                  contentScale = ContentScale.Crop
                )
              }
            }
          }
        }
      }
    }
  }
}

// Watch Reward Ads visual screen
@Composable
fun AdRewardScreen(
  points: Int,
  isPremium: Boolean,
  onWatchAdClick: () -> Unit,
  onTogglePremium: () -> Unit
) {
  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(Color(0xFFFAFAFA))
      .padding(16.dp),
    contentAlignment = Alignment.Center
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(24.dp),
      modifier = Modifier.fillMaxWidth()
    ) {

      // Large Golden points display card
      Card(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 8.dp),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
        border = BorderStroke(1.dp, Color(0xFFFFECB3))
      ) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(24.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Box(
            modifier = Modifier
              .size(64.dp)
              .clip(CircleShape)
              .background(Color(0xFFFFFDE7)),
            contentAlignment = Alignment.Center
          ) {
            Icon(
              imageVector = Icons.Filled.Star,
              contentDescription = "Points Badge Star Overlay",
              tint = Color(0xFFFBC02D),
              modifier = Modifier.size(36.dp)
            )
          }

          Spacer(modifier = Modifier.height(4.dp))

          Text(
            text = "CURRENT POINTS",
            color = Color.Gray,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp
          )

          Text(
            text = if (isPremium) "Unlimited" else "$points Points",
            color = Color(0xFF1B5E20),
            fontSize = 36.sp,
            fontWeight = FontWeight.Black
          )

          Text(
            text = if (isPremium)
              "Generations are completely free under Premium Status."
            else
              "Standard users require 1 point per high-resolution image generated.",
            color = Color.Gray,
            fontSize = 12.sp,
            textAlign = TextAlign.Center
          )
        }
      }

      // WATCH AD & EARN button
      Card(
        modifier = Modifier
          .fillMaxWidth()
          .height(110.dp)
          .padding(horizontal = 8.dp)
          .testTag("watch_ad_button")
          .clickable {
            onWatchAdClick()
          },
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
          containerColor = Color(0xFF4CAF50)
        ),
        elevation = CardDefaults.cardElevation(
          defaultElevation = 8.dp,
          pressedElevation = 2.dp
        )
      ) {
        Box(
          modifier = Modifier.fillMaxSize(),
          contentAlignment = Alignment.Center
        ) {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(16.dp)
          ) {
            Text(
              text = "WATCH AD & EARN",
              color = Color.White,
              fontSize = 24.sp,
              fontWeight = FontWeight.Bold,
              textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              text = "Earns 1 Point Instantly upon completed view",
              color = Color.White.copy(alpha = 0.85f),
              fontSize = 13.sp,
              fontWeight = FontWeight.Normal,
              textAlign = TextAlign.Center
            )
          }
        }
      }

      // Simulation Premium Management Panel Card
      Card(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 8.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
      ) {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            Icon(
              imageVector = Icons.Filled.Info,
              contentDescription = "Simulated Premium Mode Indicator",
              tint = Color(0xFFFBC02D),
              modifier = Modifier.size(20.dp)
            )
            Text(
              text = "Simulated Premium Switch",
              color = Color.White,
              fontSize = 14.sp,
              fontWeight = FontWeight.Bold
            )
          }

          Text(
            text = "Ad-Pix Premium allows instant manifestations with zero point consumption. Use this option to evaluate or test the premium user flow immediately!",
            color = Color(0xFF94A3B8),
            fontSize = 11.sp,
            lineHeight = 16.sp
          )

          Button(
            onClick = onTogglePremium,
            colors = ButtonDefaults.buttonColors(
              containerColor = if (isPremium) Color(0xFFDC2626) else Color(0xFF10B981)
            ),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.fillMaxWidth()
          ) {
            Text(
              text = if (isPremium) "Disable Simulated Premium" else "Enable Simulated Premium (Free)",
              color = Color.White,
              fontWeight = FontWeight.Medium,
              fontSize = 12.sp
            )
          }
        }
      }
    }
  }
}
