package com.example.nexus.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.LocationManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.auth.OrbitUser
import com.example.nexus.model.KnowledgePanelPerson
import com.example.nexus.model.PersonaPhoto
import com.example.nexus.model.calculatePersonAge
import com.example.ui.theme.GlassButton
import com.example.ui.theme.GlassCard
import com.example.ui.theme.GlassChip
import com.example.ui.theme.GlassInsetBox
import com.example.ui.theme.GlassTextField
import com.example.ui.theme.LocalLiquidGlassColors
import com.example.ui.theme.NexusGoogleBlue
import com.example.ui.theme.NexusGoogleGreen
import com.example.ui.theme.NexusGoogleRed
import com.example.ui.theme.NexusVibrantOrange
import com.example.ui.theme.NexusVibrantPurple
import com.example.ui.theme.Typography
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PersonalitySiteScreen(
    currentUser: OrbitUser?,
    personas: List<KnowledgePanelPerson>,
    isBusy: Boolean,
    statusMessage: String?,
    pendingClaimName: String?,
    onClearPendingClaim: () -> Unit,
    onLoadPersonas: (String, Boolean) -> Unit,
    onUploadPhoto: (ByteArray, String, String, (String?) -> Unit) -> Unit,
    onSavePersona: (KnowledgePanelPerson, Boolean, (Result<KnowledgePanelPerson>) -> Unit) -> Unit,
    onVerifyWebsite: (String, String, (Result<KnowledgePanelPerson>) -> Unit) -> Unit,
    onSubmitReport: (String, String, String) -> Unit,
    onExportJson: (String, (Result<String>) -> Unit) -> Unit,
    onDeletePersona: (String) -> Unit,
    onOpenAuth: () -> Unit,
    onSearchPersonInNexus: (String) -> Unit,
    onAssistBio: (KnowledgePanelPerson, (Result<String>) -> Unit) -> Unit = { _, _ -> },
    canEditPersona: (KnowledgePanelPerson) -> Boolean = { false },
    isOwnedPersona: (KnowledgePanelPerson) -> Boolean = { it.id.startsWith("local-") },
    onVerifyBadge: (String, String, (Result<KnowledgePanelPerson>) -> Unit) -> Unit = { _, _, _ -> },
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = LocalLiquidGlassColors.current
    val scrollState = rememberScrollState()

    var activeSection by remember { mutableIntStateOf(0) } // 0=Directory, 1=Wizard, 2=My Profiles
    var dirQuery by remember { mutableStateOf("") }

    // Wizard State
    var editingId by remember { mutableStateOf("") }
    var editingVerified by remember { mutableStateOf(false) }
    var editingVerificationSource by remember { mutableStateOf("") }
    var fullName by remember { mutableStateOf("") }
    var subtitle by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Creator") }
    var dob by remember { mutableStateOf("") }
    var isDeceased by remember { mutableStateOf(false) }
    var dod by remember { mutableStateOf("") }
    var city by remember { mutableStateOf("") }
    var nationality by remember { mutableStateOf("") }
    var spouseOrFamily by remember { mutableStateOf("") }
    var height by remember { mutableStateOf("") }
    var knownFor by remember { mutableStateOf("") }
    var bio by remember { mutableStateOf("") }
    var website by remember { mutableStateOf("") }
    var socialInstagram by remember { mutableStateOf("") }
    var socialX by remember { mutableStateOf("") }
    var socialLinkedin by remember { mutableStateOf("") }
    var socialYoutube by remember { mutableStateOf("") }
    var socialGithub by remember { mutableStateOf("") }
    var consentChecked by remember { mutableStateOf(false) }
    var savedToken by remember { mutableStateOf("") }
    val photos = remember { mutableStateListOf<PersonaPhoto>() }

    var exportJsonDialog by remember { mutableStateOf<String?>(null) }
    var deleteTarget by remember { mutableStateOf<KnowledgePanelPerson?>(null) }
    var reportTarget by remember { mutableStateOf<KnowledgePanelPerson?>(null) }
    var readOnlyProfileBlocked by remember { mutableStateOf<KnowledgePanelPerson?>(null) }
    var reportReason by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        onLoadPersonas("", false)
    }

    fun loadIntoWizard(p: KnowledgePanelPerson) {
        if (!canEditPersona(p)) {
            readOnlyProfileBlocked = p
            return
        }
        editingId = p.id
        editingVerified = p.verified
        editingVerificationSource = p.verificationSource
        fullName = p.fullName
        subtitle = p.subtitle
        category = p.category.ifBlank { "Public Figure" }
        dob = p.dob
        isDeceased = p.isDeceased
        dod = p.dod
        city = p.city
        nationality = p.nationality
        spouseOrFamily = p.spouseOrFamily
        height = p.height
        knownFor = p.knownFor
        bio = p.bio
        website = p.website
        socialInstagram = p.socialLinks["instagram"].orEmpty()
        socialX = p.socialLinks["x"].orEmpty()
        socialLinkedin = p.socialLinks["linkedin"].orEmpty()
        socialYoutube = p.socialLinks["youtube"].orEmpty()
        socialGithub = p.socialLinks["github"].orEmpty()
        savedToken = p.verificationToken
        photos.clear()
        photos.addAll(p.photos)
        consentChecked = true
        activeSection = 1
    }

    LaunchedEffect(pendingClaimName, personas) {
        if (!pendingClaimName.isNullOrBlank()) {
            val matched = personas.firstOrNull { it.fullName.equals(pendingClaimName.trim(), ignoreCase = true) }
            if (matched != null) {
                if (canEditPersona(matched)) {
                    loadIntoWizard(matched)
                } else {
                    readOnlyProfileBlocked = matched
                }
            } else {
                fullName = pendingClaimName
                activeSection = 1
            }
            onClearPendingClaim()
        }
    }

    fun resetWizard() {
        editingId = ""
        editingVerified = false
        editingVerificationSource = ""
        fullName = ""
        subtitle = ""
        category = "Creator"
        dob = ""
        isDeceased = false
        dod = ""
        city = ""
        nationality = ""
        spouseOrFamily = ""
        height = ""
        knownFor = ""
        bio = ""
        website = ""
        socialInstagram = ""
        socialX = ""
        socialLinkedin = ""
        socialYoutube = ""
        socialGithub = ""
        savedToken = ""
        photos.clear()
        consentChecked = false
    }

    // Zero-permission Photo Picker (Play policy compliant)
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                if (bytes != null && bytes.isNotEmpty()) {
                    onUploadPhoto(bytes, "persona_${System.currentTimeMillis()}.jpg", mime) { uploadedUrl ->
                        if (!uploadedUrl.isNullOrBlank()) {
                            photos.add(PersonaPhoto(url = uploadedUrl, credit = "Uploaded by profile owner", license = "User Submitted"))
                            Toast.makeText(context, "Photo uploaded!", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, "Photo upload failed. Check backend connection.", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        }
    }

    // City-only coarse location helper
    fun fillCityFromCoarseLocation() {
        runCatching {
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return
            val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
            if (!hasPerm) return
            val loc = lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
                ?: lm.getLastKnownLocation(LocationManager.PASSIVE_PROVIDER)
            if (loc == null) {
                Toast.makeText(context, "Coarse location unavailable — type city manually", Toast.LENGTH_SHORT).show()
                return
            }
            @Suppress("DEPRECATION")
            val addresses = Geocoder(context, Locale.getDefault()).getFromLocation(loc.latitude, loc.longitude, 1)
            val addr = addresses?.firstOrNull()
            val detectedCity = listOfNotNull(
                addr?.locality ?: addr?.subAdminArea,
                addr?.countryName
            ).joinToString(", ")
            if (detectedCity.isNotBlank()) {
                city = detectedCity
                Toast.makeText(context, "City detected: $detectedCity", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, "Could not resolve city — enter manually", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            fillCityFromCoarseLocation()
        } else {
            Toast.makeText(context, "Permission denied. You can enter your city manually.", Toast.LENGTH_SHORT).show()
        }
    }

    val categories = remember {
        listOf("Creator", "Developer", "Artist", "Athlete", "Founder", "Actor", "Politician", "Public Figure")
    }
    val computedAge = remember(dob, isDeceased, dod) { calculatePersonAge(dob, isDeceased, dod) }

    Column(
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("personality_site_screen")
    ) {
        // Header + Sub-nav pills
        GlassCard(elevated = true, modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painter = painterResource(id = R.drawable.nexus_logo),
                        contentDescription = "NEXUS Persona",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "NEXUS Persona",
                            style = Typography.titleLarge.copy(color = colors.textPrimary, fontWeight = FontWeight.ExtraBold)
                        )
                        Text(
                            text = "Knowledge Panel Profile Portal",
                            style = Typography.bodySmall.copy(color = colors.textSecondary)
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassChip(
                        label = "Directory",
                        selected = activeSection == 0,
                        accentColor = NexusGoogleBlue,
                        onClick = {
                            activeSection = 0
                            onLoadPersonas(dirQuery, false)
                        }
                    )
                    GlassChip(
                        label = if (editingId.isBlank()) "Create / Claim" else "Edit Profile",
                        selected = activeSection == 1,
                        accentColor = NexusVibrantPurple,
                        onClick = { activeSection = 1 }
                    )
                    GlassChip(
                        label = "My Profiles",
                        selected = activeSection == 2,
                        accentColor = NexusGoogleGreen,
                        onClick = {
                            activeSection = 2
                            onLoadPersonas("", true)
                        }
                    )
                }

                if (!statusMessage.isNullOrBlank()) {
                    GlassInsetBox(padding = 10.dp, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = statusMessage,
                            style = Typography.bodySmall.copy(color = NexusGoogleBlue, fontWeight = FontWeight.Medium)
                        )
                    }
                }
            }
        }

        if (activeSection == 0) {
            // === DIRECTORY ===
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                GlassTextField(
                    value = dirQuery,
                    onValueChange = { dirQuery = it },
                    placeholder = "Search public figures or creators...",
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                GlassButton(onClick = { onLoadPersonas(dirQuery, false) }, isPrimary = true) {
                    Text("Find", style = Typography.labelLarge.copy(color = Color.White))
                }
            }

            if (personas.isEmpty() && !isBusy) {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "No Knowledge Panel profiles matched yet. Tap 'Create / Claim' to submit a personality profile.",
                        style = Typography.bodyMedium.copy(color = colors.textSecondary)
                    )
                }
            }

            personas.forEach { person ->
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val photoUrl = person.photos.firstOrNull()?.url
                            var avatarFailed by remember(photoUrl) { mutableStateOf(false) }
                            if (!photoUrl.isNullOrBlank() && !avatarFailed) {
                                AsyncImage(
                                    model = ImageRequest.Builder(context).data(photoUrl).crossfade(true).build(),
                                    contentDescription = person.fullName,
                                    contentScale = ContentScale.Crop,
                                    onError = { avatarFailed = true },
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(CircleShape)
                                        .background(NexusVibrantPurple.copy(alpha = 0.08f))
                                )
                            } else {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(CircleShape)
                                        .background(NexusVibrantPurple.copy(alpha = 0.14f))
                                ) {
                                    Icon(Icons.Default.Person, contentDescription = null, tint = NexusVibrantPurple)
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = person.fullName,
                                        style = Typography.titleMedium.copy(color = colors.textPrimary, fontWeight = FontWeight.Bold)
                                    )
                                    if (person.verified) {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Icon(
                                            Icons.Default.Verified,
                                            contentDescription = "Verified",
                                            tint = NexusGoogleBlue,
                                            modifier = Modifier
                                                .size(18.dp)
                                                .clickable {
                                                    val src = person.verificationSource.ifBlank { "NEXUS Verified Identity" }
                                                    Toast.makeText(context, "Verified: $src", Toast.LENGTH_SHORT).show()
                                                }
                                        )
                                    }
                                }
                                Text(
                                    text = person.subtitle.ifBlank { person.category },
                                    style = Typography.bodySmall.copy(color = colors.textSecondary),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = listOfNotNull(
                                        person.city.takeIf { it.isNotBlank() },
                                        person.moderationStatus
                                    ).joinToString(" • "),
                                    style = Typography.labelSmall.copy(color = colors.textTertiary)
                                )
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            GlassChip(
                                label = "Search Panel",
                                selected = true,
                                accentColor = NexusGoogleBlue,
                                onClick = { onSearchPersonInNexus(person.fullName) }
                            )
                            if (canEditPersona(person)) {
                                GlassChip(
                                    label = "Edit",
                                    selected = false,
                                    accentColor = NexusVibrantPurple,
                                    onClick = { loadIntoWizard(person) }
                                )
                                if (!person.verified) {
                                    GlassChip(
                                        label = "Verify Badge",
                                        selected = false,
                                        accentColor = NexusGoogleBlue,
                                        onClick = {
                                            onVerifyBadge(person.id, person.website) { res ->
                                                res.onSuccess {
                                                    Toast.makeText(context, "Verified badge applied to ${it.fullName}!", Toast.LENGTH_SHORT).show()
                                                }.onFailure {
                                                    Toast.makeText(context, it.message ?: "Verification failed", Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        }
                                    )
                                }
                            }
                            GlassChip(
                                label = if (canEditPersona(person)) "Report" else "Suggest Edit",
                                selected = false,
                                accentColor = NexusVibrantOrange,
                                onClick = { reportTarget = person }
                            )
                        }
                    }
                }
            }
        } else if (activeSection == 1) {
            // === CREATE / CLAIM / EDIT WIZARD ===
            if (currentUser == null) {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Orbit Sign-In Recommended", style = Typography.titleSmall.copy(color = colors.textPrimary))
                            Text(
                                "Sign in with Orbit Connect to own and manage your verified Knowledge Panel.",
                                style = Typography.bodySmall.copy(color = colors.textSecondary)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        GlassButton(onClick = onOpenAuth, isPrimary = true) {
                            Text("Sign In", style = Typography.labelMedium.copy(color = Color.White))
                        }
                    }
                }
            }

            // Photos Section
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Profile Photos", style = Typography.titleMedium.copy(color = colors.textPrimary))
                        GlassButton(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, tint = NexusGoogleBlue, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Add Photo", style = Typography.labelMedium.copy(color = NexusGoogleBlue))
                            }
                        }
                    }
                    if (photos.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(photos) { ph ->
                                var thumbFailed by remember(ph.url) { mutableStateOf(false) }
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(86.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(NexusGoogleBlue.copy(alpha = 0.08f))
                                ) {
                                    if (!thumbFailed) {
                                        AsyncImage(
                                            model = ImageRequest.Builder(context).data(ph.url).crossfade(true).build(),
                                            contentDescription = "Persona photo",
                                            contentScale = ContentScale.Crop,
                                            onError = { thumbFailed = true },
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Icon(Icons.Default.Person, contentDescription = null, tint = NexusGoogleBlue)
                                    }
                                }
                            }
                        }
                    } else {
                        Text(
                            text = "Uses Android's zero-permission Photo Picker to upload public Knowledge Panel portraits.",
                            style = Typography.bodySmall.copy(color = colors.textTertiary)
                        )
                    }
                }
            }

            // Identity & Dates
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Identity & Biography", style = Typography.titleMedium.copy(color = colors.textPrimary))
                    GlassTextField(value = fullName, onValueChange = { fullName = it }, placeholder = "Full Name (required)", singleLine = true)
                    GlassTextField(value = subtitle, onValueChange = { subtitle = it }, placeholder = "Subtitle (e.g., Indian Software Founder)", singleLine = true)

                    Text("Category", style = Typography.labelMedium.copy(color = colors.textSecondary))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        categories.forEach { cat ->
                            GlassChip(
                                label = cat,
                                selected = category == cat,
                                accentColor = NexusVibrantPurple,
                                onClick = { category = cat }
                            )
                        }
                    }

                    GlassTextField(value = dob, onValueChange = { dob = it }, placeholder = "Date of Birth (YYYY-MM-DD)", singleLine = true)
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text("Deceased", style = Typography.bodyMedium.copy(color = colors.textPrimary), modifier = Modifier.weight(1f))
                        Switch(checked = isDeceased, onCheckedChange = { isDeceased = it })
                    }
                    if (isDeceased) {
                        GlassTextField(value = dod, onValueChange = { dod = it }, placeholder = "Date of Death (YYYY-MM-DD)", singleLine = true)
                    }
                    if (computedAge != null) {
                        Text(
                            text = if (isDeceased) "Age at passing: $computedAge years" else "Auto-computed Age: $computedAge years",
                            style = Typography.labelMedium.copy(color = NexusGoogleBlue)
                        )
                    }

                    // Coarse City-Only Location
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        GlassTextField(
                            value = city,
                            onValueChange = { city = it },
                            placeholder = "City, Country (e.g., Bengaluru, India)",
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        GlassButton(
                            onClick = {
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) fillCityFromCoarseLocation()
                                else locationPermissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                            }
                        ) {
                            Icon(Icons.Default.LocationOn, contentDescription = "Detect city", tint = NexusGoogleBlue, modifier = Modifier.size(18.dp))
                        }
                    }

                    GlassTextField(value = nationality, onValueChange = { nationality = it }, placeholder = "Nationality", singleLine = true)
                    GlassTextField(value = spouseOrFamily, onValueChange = { spouseOrFamily = it }, placeholder = "Spouse or Family (optional)", singleLine = true)
                    GlassTextField(value = height, onValueChange = { height = it }, placeholder = "Height (e.g., 1.75 m)", singleLine = true)
                    GlassTextField(value = knownFor, onValueChange = { knownFor = it }, placeholder = "Known for", singleLine = true)
                    GlassTextField(value = bio, onValueChange = { bio = it }, placeholder = "Short neutral biography...", singleLine = false)
                    GlassButton(
                        onClick = {
                            val draft = KnowledgePanelPerson(
                                id = editingId,
                                slug = "",
                                fullName = fullName.trim(),
                                subtitle = subtitle.trim(),
                                category = category,
                                city = city.trim(),
                                nationality = nationality.trim(),
                                knownFor = knownFor.trim(),
                                bio = bio.trim()
                            )
                            onAssistBio(draft) { res ->
                                res.onSuccess { polished ->
                                    bio = polished
                                    Toast.makeText(context, "Bio polished by Dino AI", Toast.LENGTH_SHORT).show()
                                }.onFailure { err ->
                                    Toast.makeText(context, err.message ?: "Dino AI assist unavailable", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        enabled = !isBusy && fullName.isNotBlank(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Image(
                                painter = painterResource(id = R.drawable.dino_logo),
                                contentDescription = "Dino AI",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .size(18.dp)
                                    .clip(CircleShape)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Polish Bio with Dino AI", style = Typography.labelLarge.copy(color = NexusVibrantPurple))
                        }
                    }
                }
            }

            // Plain Social Links & Website Verification
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Website & Social Profile URLs", style = Typography.titleMedium.copy(color = colors.textPrimary))
                    Text(
                        text = "Enter public profile URLs directly (no social login or scraping needed).",
                        style = Typography.bodySmall.copy(color = colors.textTertiary)
                    )
                    GlassTextField(value = website, onValueChange = { website = it }, placeholder = "Official Website (https://...)", singleLine = true)
                    GlassTextField(value = socialInstagram, onValueChange = { socialInstagram = it }, placeholder = "Instagram URL", singleLine = true)
                    GlassTextField(value = socialX, onValueChange = { socialX = it }, placeholder = "X / Twitter URL", singleLine = true)
                    GlassTextField(value = socialLinkedin, onValueChange = { socialLinkedin = it }, placeholder = "LinkedIn URL", singleLine = true)
                    GlassTextField(value = socialYoutube, onValueChange = { socialYoutube = it }, placeholder = "YouTube URL", singleLine = true)
                    GlassTextField(value = socialGithub, onValueChange = { socialGithub = it }, placeholder = "GitHub URL", singleLine = true)

                    if (editingId.isNotBlank()) {
                        GlassInsetBox(padding = 12.dp, modifier = Modifier.fillMaxWidth()) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Default.Verified,
                                        contentDescription = "Verification Badge",
                                        tint = if (editingVerified) NexusGoogleBlue else colors.textTertiary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (editingVerified) "NEXUS Verification Badge Active" else "Verification Badge",
                                            style = Typography.labelLarge.copy(
                                                color = if (editingVerified) NexusGoogleBlue else colors.textPrimary,
                                                fontWeight = FontWeight.Bold
                                            )
                                        )
                                        Text(
                                            text = if (editingVerified) {
                                                editingVerificationSource.ifBlank { "Verified NEXUS Persona Profile" }
                                            } else {
                                                "Tap below to verify your profile and display the blue checkmark."
                                            },
                                            style = Typography.bodySmall.copy(color = colors.textSecondary)
                                        )
                                    }
                                }

                                GlassButton(
                                    onClick = {
                                        onVerifyBadge(editingId, website) { res ->
                                            res.onSuccess { updated ->
                                                editingVerified = updated.verified
                                                editingVerificationSource = updated.verificationSource
                                                savedToken = updated.verificationToken
                                                Toast.makeText(context, "Verification badge applied!", Toast.LENGTH_SHORT).show()
                                            }.onFailure { err ->
                                                Toast.makeText(context, err.message ?: "Verification failed", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    },
                                    enabled = !isBusy,
                                    isPrimary = !editingVerified,
                                    modifier = Modifier.fillMaxWidth(),
                                    testTag = "persona_apply_verification_badge_btn"
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            Icons.Default.Verified,
                                            contentDescription = null,
                                            tint = if (editingVerified) NexusGoogleBlue else Color.White,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (editingVerified) "Verified ✓ (Refresh)" else "Verify & Apply Blue Badge",
                                            style = Typography.labelLarge.copy(
                                                color = if (editingVerified) NexusGoogleBlue else Color.White
                                            )
                                        )
                                    }
                                }

                                if (savedToken.isNotBlank()) {
                                    Text(
                                        text = "Optional website meta tag: <meta name=\"nexus-verify\" content=\"$savedToken\">",
                                        style = Typography.bodySmall.copy(fontFamily = FontFamily.Monospace, color = colors.textSecondary)
                                    )
                                    if (website.isNotBlank()) {
                                        GlassButton(
                                            onClick = {
                                                onVerifyWebsite(editingId, website) { res ->
                                                    res.onSuccess { updated ->
                                                        editingVerified = updated.verified
                                                        editingVerificationSource = updated.verificationSource
                                                        savedToken = updated.verificationToken
                                                    }
                                                }
                                            }
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = NexusGoogleGreen, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("Check Website Meta Tag", style = Typography.labelMedium.copy(color = NexusGoogleGreen))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // DPDP / GDPR Consent & Submit
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = consentChecked, onCheckedChange = { consentChecked = it })
                        Text(
                            text = "I consent to publish this public Knowledge Panel profile on NEXUS (DPDP/GDPR compliant; exportable or removable anytime).",
                            style = Typography.bodySmall.copy(color = colors.textSecondary),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        GlassButton(
                            onClick = { resetWizard() },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Reset", style = Typography.labelLarge.copy(color = colors.textSecondary))
                        }
                        GlassButton(
                            onClick = {
                                if (fullName.isBlank()) {
                                    Toast.makeText(context, "Full Name is required", Toast.LENGTH_SHORT).show()
                                    return@GlassButton
                                }
                                if (!consentChecked) {
                                    Toast.makeText(context, "Please accept publication consent", Toast.LENGTH_SHORT).show()
                                    return@GlassButton
                                }
                                val links = buildMap {
                                    if (socialInstagram.isNotBlank()) put("instagram", socialInstagram.trim())
                                    if (socialX.isNotBlank()) put("x", socialX.trim())
                                    if (socialLinkedin.isNotBlank()) put("linkedin", socialLinkedin.trim())
                                    if (socialYoutube.isNotBlank()) put("youtube", socialYoutube.trim())
                                    if (socialGithub.isNotBlank()) put("github", socialGithub.trim())
                                }
                                val person = KnowledgePanelPerson(
                                    id = editingId,
                                    slug = "",
                                    fullName = fullName.trim(),
                                    subtitle = subtitle.trim(),
                                    category = category,
                                    photos = photos.toList(),
                                    dob = dob.trim(),
                                    isDeceased = isDeceased,
                                    dod = dod.trim(),
                                    age = computedAge,
                                    city = city.trim(),
                                    nationality = nationality.trim(),
                                    spouseOrFamily = spouseOrFamily.trim(),
                                    height = height.trim(),
                                    knownFor = knownFor.trim(),
                                    bio = bio.trim(),
                                    website = website.trim(),
                                    socialLinks = links
                                )
                                onSavePersona(person, consentChecked) { res ->
                                    res.onSuccess { saved ->
                                        editingId = saved.id
                                        editingVerified = saved.verified
                                        editingVerificationSource = saved.verificationSource
                                        savedToken = saved.verificationToken
                                        Toast.makeText(context, "Published ${saved.fullName} — now searchable on NEXUS!", Toast.LENGTH_SHORT).show()
                                    }.onFailure { err ->
                                        Toast.makeText(context, err.message ?: "Save failed", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            enabled = !isBusy,
                            isPrimary = true,
                            modifier = Modifier.weight(2f)
                        ) {
                            Text(if (editingId.isBlank()) "Publish Profile" else "Save Changes", style = Typography.labelLarge.copy(color = Color.White))
                        }
                    }

                    if (editingId.isNotBlank() && fullName.isNotBlank()) {
                        GlassButton(
                            onClick = { onSearchPersonInNexus(fullName.trim()) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Search, contentDescription = null, tint = NexusGoogleBlue, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("View \"${fullName.trim()}\" in NEXUS Search", style = Typography.labelMedium.copy(color = NexusGoogleBlue))
                            }
                        }
                    }
                }
            }
        } else {
            // === MY PROFILES (STRICT OWNER FILTER / VERIFY BADGE / EXPORT / EDIT / DELETE) ===
            val mine = personas.filter { isOwnedPersona(it) }
            if (currentUser == null) {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            "Sign in with Orbit Connect to sync across devices.",
                            style = Typography.bodySmall.copy(color = colors.textSecondary),
                            modifier = Modifier.weight(1f)
                        )
                        GlassButton(onClick = onOpenAuth, isPrimary = true) {
                            Text("Sign In", style = Typography.labelMedium.copy(color = Color.White))
                        }
                    }
                }
            }
            if (mine.isEmpty()) {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "You haven't created a Persona profile yet. Use the Create tab to publish your own Knowledge Panel.",
                        style = Typography.bodyMedium.copy(color = colors.textSecondary)
                    )
                }
            }
            mine.forEach { person ->
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(person.fullName, style = Typography.titleMedium.copy(color = colors.textPrimary, fontWeight = FontWeight.Bold))
                                if (person.verified) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Icon(Icons.Default.Verified, contentDescription = "Verified", tint = NexusGoogleBlue, modifier = Modifier.size(16.dp))
                                }
                            }
                            Text("${person.subtitle} • ${person.moderationStatus}", style = Typography.bodySmall.copy(color = colors.textSecondary))
                        }
                        if (!person.verified) {
                            IconButton(
                                onClick = {
                                    onVerifyBadge(person.id, person.website) { res ->
                                        res.onSuccess {
                                            Toast.makeText(context, "Verified badge applied to ${it.fullName}!", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                            ) {
                                Icon(Icons.Default.Verified, contentDescription = "Verify Badge", tint = NexusGoogleBlue)
                            }
                        }
                        IconButton(onClick = { onSearchPersonInNexus(person.fullName) }) {
                            Icon(Icons.Default.Search, contentDescription = "Search on NEXUS", tint = NexusVibrantPurple)
                        }
                        IconButton(onClick = { loadIntoWizard(person) }) {
                            Icon(Icons.Default.Edit, contentDescription = "Edit", tint = NexusGoogleBlue)
                        }
                        IconButton(onClick = {
                            onExportJson(person.id) { res ->
                                res.onSuccess { json -> exportJsonDialog = json }
                            }
                        }) {
                            Icon(Icons.Default.Download, contentDescription = "Export JSON", tint = NexusGoogleGreen)
                        }
                        IconButton(onClick = { deleteTarget = person }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete", tint = NexusGoogleRed)
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }

    exportJsonDialog?.let { json ->
        AlertDialog(
            onDismissRequest = { exportJsonDialog = null },
            containerColor = Color.White,
            title = { Text("Persona JSON Export", style = Typography.titleMedium.copy(color = colors.textPrimary)) },
            text = {
                Text(
                    text = json.take(1600),
                    style = Typography.bodySmall.copy(fontFamily = FontFamily.Monospace, color = colors.textSecondary)
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("Persona JSON", json))
                    Toast.makeText(context, "JSON copied", Toast.LENGTH_SHORT).show()
                    exportJsonDialog = null
                }) {
                    Text("Copy JSON", color = NexusGoogleBlue, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { exportJsonDialog = null }) {
                    Text("Close", color = colors.textSecondary)
                }
            }
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            containerColor = Color.White,
            title = { Text("Delete Profile?", style = Typography.titleMedium.copy(color = colors.textPrimary)) },
            text = { Text("Permanently remove ${target.fullName} from NEXUS Knowledge Panels?") },
            confirmButton = {
                TextButton(onClick = {
                    onDeletePersona(target.id)
                    deleteTarget = null
                }) {
                    Text("Delete", color = NexusGoogleRed, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text("Cancel", color = colors.textSecondary)
                }
            }
        )
    }

    reportTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { reportTarget = null },
            containerColor = Color.White,
            title = { Text("Report or Request Removal", style = Typography.titleMedium.copy(color = colors.textPrimary)) },
            text = {
                GlassTextField(
                    value = reportReason,
                    onValueChange = { reportReason = it },
                    placeholder = "Enter correction or removal reason...",
                    singleLine = false
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (reportReason.isNotBlank()) {
                        onSubmitReport(target.id, "CORRECTION", reportReason.trim())
                        reportReason = ""
                        reportTarget = null
                    }
                }) {
                    Text("Submit", color = NexusGoogleBlue, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { reportTarget = null }) {
                    Text("Cancel", color = colors.textSecondary)
                }
            }
        )
    }

    readOnlyProfileBlocked?.let { blocked ->
        AlertDialog(
            onDismissRequest = { readOnlyProfileBlocked = null },
            containerColor = Color.White,
            title = { Text("Profile Protected", style = Typography.titleMedium.copy(color = colors.textPrimary)) },
            text = {
                Text(
                    "\"${blocked.fullName}\" is a verified public or owner-managed Knowledge Panel. Only its verified owner can edit it. You can suggest a factual correction or create your own personal profile.",
                    style = Typography.bodySmall.copy(color = colors.textSecondary)
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val target = blocked
                    readOnlyProfileBlocked = null
                    reportTarget = target
                }) {
                    Text("Suggest Edit", color = NexusGoogleBlue, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    readOnlyProfileBlocked = null
                    resetWizard()
                    activeSection = 1
                }) {
                    Text("Create Own Profile", color = NexusVibrantPurple)
                }
            }
        )
    }
}
