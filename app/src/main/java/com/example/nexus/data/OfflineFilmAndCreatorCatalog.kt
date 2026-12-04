package com.example.nexus.data

import com.example.nexus.model.KnowledgePanelPerson
import com.example.nexus.model.calculatePersonAge

/**
 * Compact curated catalog of additional real Indian & global film stars (Bollywood, South,
 * Bhojpuri, Bengali, Marathi, Punjabi, Odia, Hollywood), Indian YouTubers (200K–45M+ subs),
 * and Instagram creators (100K–40M+ followers) for instant 0 ms offline Knowledge Panels.
 *
 * Any celebrity, film star, YouTuber (200K+), or Instagram creator (100K+) outside this list
 * is resolved live on demand via Wikidata (11M+ humans), Wikipedia, YouTube & Instagram.
 */
internal object OfflineFilmAndCreatorCatalog {

    private fun p(
        slug: String,
        name: String,
        subtitle: String,
        category: String,
        city: String,
        knownFor: String,
        dob: String = "",
        nationality: String = "Indian",
        isDeceased: Boolean = false,
        dod: String = "",
        wp: String = name.replace(' ', '_'),
        yt: String = "",
        ig: String = ""
    ): KnowledgePanelPerson {
        val socials = buildMap {
            if (yt.isNotBlank()) put("youtube", "https://www.youtube.com/$yt")
            if (ig.isNotBlank()) put("instagram", "https://www.instagram.com/$ig/")
        }
        val sourceUrl = when {
            wp.isNotBlank() -> "https://en.wikipedia.org/wiki/$wp"
            yt.isNotBlank() -> "https://www.youtube.com/$yt"
            ig.isNotBlank() -> "https://www.instagram.com/$ig/"
            else -> "https://personality.shivonex.com/$slug"
        }
        val sourceLabel = when {
            wp.isNotBlank() -> "Wikipedia"
            yt.isNotBlank() -> "YouTube"
            ig.isNotBlank() -> "Instagram"
            else -> "NEXUS Persona"
        }
        val verb = if (isDeceased) "was" else "is"
        val bio = "$name $verb a ${subtitle.lowercase()} based in $city. Known for $knownFor."
        return KnowledgePanelPerson(
            id = "global-$slug",
            slug = slug,
            fullName = name,
            subtitle = subtitle,
            category = category,
            verified = true,
            claimed = false,
            verificationSource = "NEXUS Global Knowledge Graph",
            verificationToken = "nx-verify-$slug",
            photos = listOf(OfflineCreatorsAndStarsCatalog.defaultPortraitPhoto(name, category)),
            dob = dob,
            isDeceased = isDeceased,
            dod = dod,
            age = calculatePersonAge(dob, isDeceased, dod),
            city = city,
            nationality = nationality,
            knownFor = knownFor,
            bio = bio,
            website = sourceUrl,
            sourceLabel = sourceLabel,
            sourceUrl = sourceUrl,
            socialLinks = socials,
            updatedAt = 1_701_000_000_000L
        )
    }

    fun additionalStarsAndCreators(): List<KnowledgePanelPerson> = listOf(
        // === INDIAN YOUTUBERS (200K - 45M+ SUBS) ===
        p("mr-indian-hacker", "MR. INDIAN HACKER", "Indian Science & Experiment YouTuber (Dilraj Singh Rawat)", "Creator", "Ajmer, Rajasthan, India", "Science experiments & mega challenges (44M+ YouTube subscribers)", "1996-01-08", wp = "", yt = "@MRINDIANHACKER", ig = "dilraj_singh_rawat"),
        p("crazy-xyz", "Crazy XYZ", "Indian Experiment YouTuber (Amit Sharma)", "Creator", "Bansur, Rajasthan, India", "Science stunts & IIT Roorkee alumnus (33M+ YouTube subscribers)", "2000-09-11", wp = "", yt = "@CrazyXYZ", ig = "crazyxyz_official"),
        p("lakshay-chaudhary", "Lakshay Chaudhary", "Indian YouTuber & Commentator", "Creator", "Muzaffarnagar, Uttar Pradesh, India", "Satirical commentary & vlogs (3M+ YouTube subscribers)", "1998-06-21", wp = "", yt = "@lakshaychaudhary", ig = "lakshayonly"),
        p("thugesh", "Thugesh", "Indian YouTuber & Roaster (Mahesh Keshwala)", "Creator", "Mumbai, Maharashtra, India", "The Thugesh Show & commentary (6.6M+ YouTube subscribers)", "1996-09-25", wp = "", yt = "@Thugesh", ig = "maheshkeshwala"),
        p("mumbiker-nikhil", "Mumbiker Nikhil", "Indian Moto-Vlogger & Travel YouTuber (Nikhil Sharma)", "Creator", "Mumbai, Maharashtra, India", "Moto-vlogging pioneer in India (4M+ YouTube subscribers)", "1991-09-07", wp = "Nikhil_Sharma_(YouTuber)", yt = "@MumbikerNikhil", ig = "nikkkhil"),
        p("uk07-rider", "The UK07 Rider", "Indian Moto-Vlogger & Reality Star (Anurag Dobhal)", "Creator", "Dehradun, Uttarakhand, India", "Superbike vlogs & Bigg Boss 17 (7.8M+ YouTube subscribers)", "1997-09-18", wp = "Anurag_Dobhal", yt = "@TheUK07Rider", ig = "anurag_dobhal"),
        p("js-films", "JS Films", "Indian Moto-Vlogger (Jasminder Singh)", "Creator", "New Delhi, India", "Superbike reviews & road trips (4.4M+ YouTube subscribers)", wp = "", yt = "@jsfilmsindia", ig = "jsfilmsindia"),
        p("jatt-prabhjot", "Jatt Prabhjot", "Indian Moto-Vlogger & Creator (Prabhjot Singh)", "Creator", "New Delhi, India", "Superbike & car vlogs (4.6M+ YouTube subscribers)", "1992-07-02", wp = "", yt = "@jattprabhjot", ig = "jatt_prabhjot"),
        p("gyan-gaming", "Gyan Gaming", "Indian Gaming YouTuber (Sujan Mistri)", "Creator", "Kolkata, West Bengal, India", "Free Fire & livestreams (17M+ YouTube subscribers)", "1996-01-23", wp = "", yt = "@GyanGaming", ig = "gyangaming"),
        p("badge-99", "Badge 99", "Indian Gaming YouTuber (Bharat)", "Creator", "New Delhi, India", "Free Fire comedy & montages (11M+ YouTube subscribers)", wp = "", yt = "@Badge99ff", ig = "badge99_official"),
        p("tonde-gamer", "Tonde Gamer", "Gaming YouTuber (Sarju Giri)", "Creator", "Kathmandu / India", "Free Fire gameplay & streams (14M+ YouTube subscribers)", nationality = "Nepali", wp = "", yt = "@TondeGamer", ig = "tondegamer"),
        p("two-side-gamers", "Two Side Gamers", "Indian Gaming Duo (Ritwik Jain & Jash Dhoka)", "Creator", "Mumbai, Maharashtra, India", "TSG Army esports & gaming (13M+ YouTube subscribers)", wp = "", yt = "@TwoSideGamersYT", ig = "twosidegamers"),
        p("beastboyshub", "BeastBoyShub", "Indian Variety Gaming YouTuber (Shubham Saini)", "Creator", "New Delhi, India", "Story-mode PC & console gameplay (6.5M+ YouTube subscribers)", "1999-05-03", wp = "", yt = "@BeastBoyShub", ig = "beastboyshub"),
        p("gamerfleet", "GamerFleet", "Indian Minecraft & Esports Streamer (Anshu Bisht)", "Creator", "Haldwani, Uttarakhand, India", "Minecraft SMP & Herobrine series (4.5M+ YouTube subscribers)", "1996-11-11", wp = "", yt = "@GamerFleet", ig = "gamerfleetog"),
        p("smartypie", "YesSmartyPie", "Indian Minecraft YouTuber (Himanshu)", "Creator", "Uttarakhand, India", "Minecraft survival series (4.8M+ YouTube subscribers)", wp = "", yt = "@YesSmartyPie", ig = "yessmartypie"),
        p("rawknee", "The RawKnee Show", "Indian YouTuber & Streamer (Rony Dasgupta)", "Creator", "Mumbai, Maharashtra, India", "RIP English comedy & gaming streams (2.2M+ YouTube subscribers)", "1995-03-01", wp = "", yt = "@TheRawKneeShow", ig = "therawknee"),
        p("wanderers-hub", "Wanderers Hub", "Indian Travel & Lifestyle YouTuber (Prerna Malhan)", "Creator", "New Delhi, India", "Travel vlogs & family challenges (11M+ YouTube subscribers)", "1990-04-06", wp = "", yt = "@WanderersHub", ig = "wanderershub"),
        p("rajat-dalal", "Rajat Dalal", "Indian Powerlifter & Reality Personality", "Creator", "Faridabad, Haryana, India", "Powerlifting, fitness reels & Bigg Boss 18", "1996-01-12", wp = "", ig = "rajat_9629"),
        p("lovekesh-kataria", "Lovekesh Kataria", "Indian YouTuber & Bigg Boss OTT 3 Contestant", "Creator", "Gurugram, Haryana, India", "Elvish Yadav vlogs, Bigg Boss OTT 3 & daily vlogs (2M+ subs)", "1997-09-28", wp = "", yt = "@LovekeshKataria", ig = "corrupt_tuber"),
        p("gyan-therapy", "Gyan Therapy", "Indian Tech YouTuber (Rakesh)", "Creator", "Lucknow, Uttar Pradesh, India", "Honest smartphone reviews & tech explainers (3.8M+ subs)", wp = "", yt = "@GyanTherapy", ig = "gyantherapy"),
        p("techbar", "TechBar", "Indian Tech YouTuber (Sanchit Shokeen)", "Creator", "New Delhi, India", "Cinematic smartphone & gadget reviews (5M+ subscribers)", "1996-01-01", wp = "", yt = "@TechBar", ig = "sanchitshokeen"),
        p("venoms-tech", "Venom's Tech", "Indian PC & Laptop Reviewer (Arjun)", "Creator", "India", "Gaming laptops, PC builds & tech reviews (1.8M+ subscribers)", wp = "", yt = "@VenomsTech", ig = "venomstech"),
        p("technical-sagar", "Technical Sagar", "Indian Cybersecurity YouTuber (Abhishek Sagar)", "Creator", "Mumbai, Maharashtra, India", "Ethical hacking, cyber awareness & tech news (4.3M+ subs)", wp = "", yt = "@TechnicalSagar", ig = "theabhisheksagar"),
        p("think-school", "Think School", "Indian Business Case-Study Channel (Ganeshprasad)", "Creator", "Pune, Maharashtra, India", "Geopolitics & business case studies (4.4M+ YouTube subscribers)", wp = "", yt = "@ThinkSchool", ig = "thethinkschool"),
        p("vikas-divyakirti", "Dr. Vikas Divyakirti", "Indian Educator & Founder of Drishti IAS", "Creator", "New Delhi, India", "Drishti IAS, UPSC mentorship & 12th Fail film appearance", "1973-12-26", wp = "Vikas_Divyakirti", yt = "@DrishtiIASvideos"),
        p("avadh-ojha", "Avadh Ojha", "Indian Educator & Motivational Speaker", "Creator", "Gonda / New Delhi, India", "UPSC history lectures & viral Ray Avadh Ojha sessions", "1984-07-03", wp = "Avadh_Ojha"),
        p("love-babbar", "Love Babbar", "Indian Coding Educator & Co-founder of CodeHelp", "Creator", "New Delhi, India", "DSA Supreme course & placement mentorship (700K+ subs)", wp = "", yt = "@LoveBabbar", ig = "lovebabbar1"),
        p("hitesh-choudhary", "Hitesh Choudhary", "Indian Tech Educator (Chai aur Code)", "Creator", "Jaipur, Rajasthan, India", "Chai aur Code, JavaScript, Python & backend bootcamps (1M+ subs)", wp = "", yt = "@chaiaurcode", ig = "hiteshchoudharyofficial"),
        p("kunal-kushwaha", "Kunal Kushwaha", "Indian Developer Advocate & Educator", "Creator", "New Delhi, India", "Java + DSA bootcamp & DevOps tutorials (700K+ subs)", wp = "", yt = "@KunalKushwaha"),
        p("pranjal-kamra", "Pranjal Kamra", "Indian Investor & Finology CEO", "Creator", "Raipur, Chhattisgarh, India", "Value investing & personal finance on YouTube (6.3M+ subs)", "1993-02-07", wp = "", yt = "@pranjalkamra", ig = "pranjalkamra"),
        p("akshat-shrivastava", "Akshat Shrivastava", "Indian Finance Educator & Macro Investor", "Creator", "Goa / India", "Stock market & macroeconomics explainers (2.2M+ subs)", wp = "", yt = "@AkshatZayn", ig = "akshat.world"),
        p("pushkar-raj-thakur", "Pushkar Raj Thakur", "Indian Business Coach & Finance Creator", "Creator", "New Delhi, India", "Stock market & business training (13M+ YouTube subscribers)", "1995-02-11", wp = "", yt = "@PushkarRajThakurOfficial", ig = "pushkarrajthakur"),
        p("village-cooking-channel", "Village Cooking Channel", "Indian Tamil Culinary YouTube Team", "Creator", "Pudukkottai, Tamil Nadu, India", "Traditional outdoor feast cooking (26M+ YouTube subscribers)", wp = "Village_Cooking_Channel", yt = "@VillageCookingChannel"),
        p("your-food-lab", "Sanjyot Keer (Your Food Lab)", "Indian Chef & Culinary Creator", "Creator", "Mumbai, Maharashtra, India", "MasterChef India producer & Your Food Lab (6.5M+ subs)", "1992-07-11", wp = "Sanjyot_Keer", yt = "@YourFoodLab", ig = "sanjyotkeer"),
        p("bharatzkitchen", "Bharatzkitchen", "Indian Culinary YouTuber (Bharat)", "Creator", "New Delhi, India", "Easy Hindi home recipes (15M+ YouTube subscribers)", wp = "", yt = "@bharatzkitchenHINDI", ig = "bharatzkitchen"),
        p("sagars-kitchen", "Sagar's Kitchen", "Indian Culinary Shorts Creator", "Creator", "Mumbai / Odisha, India", "Viral Hindi voiceover recipe shorts (9M+ subscribers)", wp = "", yt = "@SagarsKitchen"),
        p("mr-gulua", "Mr. Gulua", "Indian Odia Comedy YouTuber (Rakesh Mohanty)", "Creator", "Bhubaneswar, Odisha, India", "Viral Odia comedy sketches & web series (1.5M+ subscribers)", wp = "", yt = "@MrGulua", ig = "mrgulua"),
        p("kuna-tripathy", "Kuna Tripathy", "Indian Odia Actor, Writer & Anchor", "Actor", "Cuttack / Bhubaneswar, Odisha, India", "Ollywood cinema, News Fuse & OFDC chairman", "1968-06-15", wp = "Kuna_Tripathy"),
        p("jordindian", "Jordindian", "Indian Comedy Duo (Naser Al Azzeh & Vineeth Kumar)", "Creator", "Bengaluru, Karnataka, India", "Sketch comedy, Types of Friends & music (3M+ subscribers)", wp = "Jordindian", yt = "@jordindian", ig = "thejordindian"),
        p("jitendra-kumar", "Jitendra Kumar", "Indian Actor (Jeetu Bhaiya)", "Actor", "Khairthal, Rajasthan / Mumbai, India", "Panchayat, Kota Factory, TVF Pitchers & Shubh Mangal Zyada Saavdhan", "1990-09-01", wp = "Jitendra_Kumar", ig = "jitendrak1"),
        p("shwetabh-gangwar", "Shwetabh Gangwar", "Indian Author & Self-Improvement YouTuber", "Creator", "Chandigarh, India", "The Rudest Book Ever & MensXP/Gangsta Perspectives (2.2M+ subs)", wp = "", yt = "@ShwetabhGangwar1", ig = "shwetabhgangwar1"),

        // === INDIAN INSTAGRAM STARS (100K - 40M+ FOLLOWERS) ===
        p("nagma-mirajkar", "Nagma Mirajkar", "Indian Fashion & Beauty Creator (8M+ IG Followers)", "Creator", "Mumbai, Maharashtra, India", "Fashion, travel, makeup reels & Atrangz", "1992-01-24", wp = "", ig = "nagmamirajkar"),
        p("arishfa-khan", "Arishfa Khan", "Indian Actress & Instagram Star (30M+ IG Followers)", "Creator", "Shahjahanpur / Mumbai, India", "Ek Veer Ki Ardaas Veera, Jeannie Aur Juju & viral Instagram reels", "2003-04-03", wp = "Arishfa_Khan", ig = "arishfakhan138"),
        p("nisha-guragain", "Nisha Guragain", "Indian Actress & Creator (8M+ IG Followers)", "Creator", "Mumbai, Maharashtra, India", "Music videos & Instagram lifestyle reels", "1997-10-02", wp = "", ig = "iamnishaguragain"),
        p("ashnoor-kaur", "Ashnoor Kaur", "Indian Actress & Creator (9.7M+ IG Followers)", "Actor", "New Delhi / Mumbai, India", "Yeh Rishta Kya Kehlata Hai, Patiala Babes & Manmarziyaan", "2004-05-03", wp = "Ashnoor_Kaur", ig = "ashnoorkaur"),
        p("siddharth-nigam", "Siddharth Nigam", "Indian Actor & Gymnast (11M+ IG Followers)", "Actor", "Prayagraj / Mumbai, India", "Dhoom 3, Aladdin - Naam Toh Suna Hoga & Kisi Ka Bhai Kisi Ki Jaan", "2000-09-13", wp = "Siddharth_Nigam", ig = "thesiddharthnigam"),
        p("reem-shaikh", "Reem Shaikh", "Indian Actress & Creator (6M+ IG Followers)", "Actor", "Mumbai, Maharashtra, India", "Tujhse Hai Raabta, Fanaa & Gul Makai", "2002-09-08", wp = "Reem_Shaikh", ig = "reem_sameer8"),
        p("aashika-bhatia", "Aashika Bhatia", "Indian Actress & Creator (6.5M+ IG Followers)", "Creator", "Surat / Mumbai, India", "Prem Ratan Dhan Payo, Bigg Boss OTT 2 & Instagram reels", "1999-12-15", wp = "Aashika_Bhatia", ig = "_aashikabhatia_"),
        p("sameeksha-sud", "Sameeksha Sud", "Indian Actress & Creator (11M+ IG Followers)", "Creator", "Mumbai, Maharashtra, India", "Teentigada trio, Baal Veer & lifestyle reels", "1993-04-25", wp = "", ig = "sameeksha.sud_"),
        p("vishal-pandey", "Vishal Pandey", "Indian Creator & Actor (9.5M+ IG Followers)", "Creator", "Mumbai, Maharashtra, India", "Teentigada trio, Bigg Boss OTT 3 & music videos", "1997-12-01", wp = "", ig = "vishalpandey_21"),
        p("bhavin-bhanushali", "Bhavin Bhanushali", "Indian Actor & Creator (5M+ IG Followers)", "Creator", "Mumbai, Maharashtra, India", "De De Pyaar De, Splitsvilla 12 & Teentigada", "1997-08-19", wp = "", ig = "bhavin_333"),
        p("hasnain-khan", "Hasnain Khan", "Indian Creator & Model (15M+ IG Followers)", "Creator", "Mumbai, Maharashtra, India", "Team 07 & Hindi/Punjabi music videos", "1997-06-12", wp = "", ig = "hasnaink07"),
        p("adnaan-shaikh", "Adnaan Shaikh", "Indian Creator & Reality Star (12M+ IG Followers)", "Creator", "Mumbai, Maharashtra, India", "Team 07, Ace of Space 2 & Bigg Boss OTT 3", "1996-08-06", wp = "", ig = "adnaan_07dz"),
        p("rohit-zinjurke", "Rohit Zinjurke", "Indian Creator & Model (26M+ IG Followers)", "Creator", "Surat, Gujarat, India", "Fashion reels & music videos", "1999-05-05", wp = "", ig = "rohittt_09_"),
        p("gima-ashi", "Garima Chaurasia (Gima Ashi)", "Indian Creator & Model (12M+ IG Followers)", "Creator", "Haridwar / Mumbai, India", "Boht Hard viral reel & music videos", "1997-08-28", wp = "", ig = "gima_ashi"),
        p("nancy-tyagi", "Nancy Tyagi", "Indian Fashion Designer & Creator (3M+ IG Followers)", "Creator", "Baraut, Uttar Pradesh / Delhi, India", "Self-stitched Cannes Film Festival red carpet gown", "2000-08-16", wp = "Nancy_Tyagi", ig = "nancytyagi___"),
        p("apoorva-mukhija", "Apoorva Mukhija (The Rebel Kid)", "Indian Digital Creator & Actress (3M+ IG Followers)", "Creator", "Noida / Mumbai, India", "Storytime comedy reels & Nadaaniyan", "2001-07-28", wp = "", ig = "the.rebel.kid"),
        p("dharna-durga", "Dharna Durga", "Indian Comedy Creator (2M+ IG Followers)", "Creator", "New Delhi, India", "Relatable Indian mom & wedding character reels", wp = "", ig = "dharnaaaaa"),
        p("komal-pandey", "Komal Pandey", "Indian Fashion Creator (2M+ IG Followers)", "Creator", "New Delhi, India", "Experimental fashion styling & POPxo alumna", "1994-06-18", wp = "Komal_Pandey", ig = "komalpandeyofficial"),
        p("niharika-nm", "Niharika NM", "Indian Digital Creator & Actress (3.4M+ IG Followers)", "Creator", "Chennai / Bengaluru / LA", "Cannes representation & relatable South Indian comedy reels", "1997-07-04", wp = "Niharika_NM", ig = "niharika_nm"),
        p("kritika-khurana", "Kritika Khurana (That Boho Girl)", "Indian Fashion & Travel Creator (1.8M+ IG Followers)", "Creator", "New Delhi, India", "That Boho Girl fashion blog & podcast", "1993-04-21", wp = "", ig = "thatbohogirl"),
        p("danish-zehen", "Danish Zehen", "Indian Vlogger, Model & Reality TV Personality", "Creator", "Mumbai, Maharashtra, India", "Ace of Space 1 & youth lifestyle vlogs (#Fambruh)", "1996-03-16", isDeceased = true, dod = "2018-12-20", wp = "Danish_Zehen"),

        // === BOLLYWOOD, INDIAN FILM LEGENDS & MODERN STARS ===
        p("amitabh-bachchan", "Amitabh Bachchan", "Indian Film Actor • Padma Vibhushan", "Actor", "Mumbai, Maharashtra, India", "Sholay, Deewaar, Piku, Kalki 2898 AD & Kaun Banega Crorepati", "1942-10-11", wp = "Amitabh_Bachchan", ig = "amitabhbachchan"),
        p("dharmendra", "Dharmendra", "Indian Veteran Film Actor • Padma Bhushan", "Actor", "Mumbai, Maharashtra, India", "Sholay, Chupke Chupke, Phool Aur Patthar & Apne", "1935-12-08", wp = "Dharmendra"),
        p("madhuri-dixit", "Madhuri Dixit", "Indian Actress & Classical Dancer • Padma Shri", "Actor", "Mumbai, Maharashtra, India", "Hum Aapke Hain Koun, Dil To Pagal Hai & Devdas", "1967-05-15", wp = "Madhuri_Dixit", ig = "madhuridixitnene"),
        p("kajol", "Kajol", "Indian Film Actress • Padma Shri", "Actor", "Mumbai, Maharashtra, India", "Dilwale Dulhania Le Jayenge, Kuch Kuch Hota Hai & Fanaa", "1974-08-05", wp = "Kajol", ig = "kajol"),
        p("rani-mukerji", "Rani Mukerji", "Indian Film Actress", "Actor", "Mumbai, Maharashtra, India", "Black, Mardaani, Hichki & Mrs. Chatterjee vs Norway", "1978-03-21", wp = "Rani_Mukerji"),
        p("vidya-balan", "Vidya Balan", "Indian Film Actress • National Award Winner", "Actor", "Mumbai, Maharashtra, India", "The Dirty Picture, Kahaani, Bhool Bhulaiyaa & Tumhari Sulu", "1979-01-01", wp = "Vidya_Balan", ig = "balanvidya"),
        p("kangana-ranaut", "Kangana Ranaut", "Indian Actress, Filmmaker & MP (Mandi)", "Actor", "Manali / Mumbai, India", "Queen, Tanu Weds Manu (4 National Film Awards) & Member of Parliament", "1987-03-23", wp = "Kangana_Ranaut", ig = "kanganaranaut"),
        p("taapsee-pannu", "Taapsee Pannu", "Indian Film Actress", "Actor", "New Delhi / Mumbai, India", "Pink, Thappad, Badla, Haseen Dillruba & Dunki", "1987-08-01", wp = "Taapsee_Pannu", ig = "taapsee"),
        p("yami-gautam", "Yami Gautam", "Indian Film Actress", "Actor", "Chandigarh / Mumbai, India", "Vicky Donor, Uri, A Thursday & Article 370", "1988-11-28", wp = "Yami_Gautam", ig = "yamigautam"),
        p("jacqueline-fernandez", "Jacqueline Fernandez", "Sri Lankan-Indian Film Actress", "Actor", "Mumbai, Maharashtra, India", "Kick, Housefull series, Race 2 & Judwaa 2", "1985-08-11", nationality = "Sri Lankan", wp = "Jacqueline_Fernandez", ig = "jacquelienefernandez"),
        p("sonakshi-sinha", "Sonakshi Sinha", "Indian Film Actress", "Actor", "Mumbai, Maharashtra, India", "Dabangg, Lootera, Dahaad & Heeramandi", "1987-06-02", wp = "Sonakshi_Sinha", ig = "aslisona"),
        p("parineeti-chopra", "Parineeti Chopra", "Indian Actress & Singer", "Actor", "Ambala / Mumbai, India", "Ishaqzaade, Hasee Toh Phasee & Amar Singh Chamkila", "1988-10-22", wp = "Parineeti_Chopra", ig = "parineetichopra"),
        p("rakul-preet-singh", "Rakul Preet Singh", "Indian Film Actress", "Actor", "New Delhi / Mumbai, India", "De De Pyaar De, Runway 34 & Telugu/Tamil films", "1990-10-10", wp = "Rakul_Preet_Singh", ig = "rakulpreet"),
        p("bhumi-pednekar", "Bhumi Pednekar", "Indian Film Actress", "Actor", "Mumbai, Maharashtra, India", "Dum Laga Ke Haisha, Toilet: Ek Prem Katha & Badhaai Do", "1989-07-18", wp = "Bhumi_Pednekar", ig = "bhumipednekar"),
        p("sanya-malhotra", "Sanya Malhotra", "Indian Film Actress", "Actor", "New Delhi / Mumbai, India", "Dangal, Badhaai Ho, Pagglait, Kathal & Jawan", "1992-02-25", wp = "Sanya_Malhotra", ig = "sanyamalhotra_"),
        p("wamiqa-gabbi", "Wamiqa Gabbi", "Indian Film & Series Actress", "Actor", "Chandigarh / Mumbai, India", "Jubilee, Khufiya, Grahan & Baby John", "1993-09-29", wp = "Wamiqa_Gabbi", ig = "wamiqagabbi"),
        p("john-abraham", "John Abraham", "Indian Actor & Producer", "Actor", "Mumbai, Maharashtra, India", "Dhoom, Force, Pathaan, Madras Cafe & Parmanu", "1972-12-17", wp = "John_Abraham", ig = "thejohnabraham"),
        p("emraan-hashmi", "Emraan Hashmi", "Indian Film Actor", "Actor", "Mumbai, Maharashtra, India", "Murder, Jannat, Once Upon a Time in Mumbaai & Tiger 3", "1979-03-24", wp = "Emraan_Hashmi", ig = "therealemraan"),
        p("sidharth-malhotra", "Sidharth Malhotra", "Indian Film Actor", "Actor", "New Delhi / Mumbai, India", "Student of the Year, Shershaah, Ek Villain & Kapoor & Sons", "1985-01-16", wp = "Sidharth_Malhotra", ig = "sidmalhotra"),
        p("aditya-roy-kapur", "Aditya Roy Kapur", "Indian Film Actor", "Actor", "Mumbai, Maharashtra, India", "Aashiqui 2, Yeh Jawaani Hai Deewani & The Night Manager", "1985-11-16", wp = "Aditya_Roy_Kapur", ig = "adityaroykapur"),
        p("abhishek-bachchan", "Abhishek Bachchan", "Indian Actor & Producer", "Actor", "Mumbai, Maharashtra, India", "Guru, Yuva, Dhoom series, Dasvi & Ghoomer", "1976-02-05", wp = "Abhishek_Bachchan", ig = "bachchan"),
        p("nawazuddin-siddiqui", "Nawazuddin Siddiqui", "Indian Film Actor", "Actor", "Budhana / Mumbai, India", "Gangs of Wasseypur, Sacred Games, Manjhi & Manto", "1974-05-19", wp = "Nawazuddin_Siddiqui", ig = "nawazuddin._siddiqui"),
        p("irrfan-khan", "Irrfan Khan", "Indian Actor • Padma Shri", "Actor", "Jaipur / Mumbai, India", "Paan Singh Tomar, The Lunchbox, Piku & Life of Pi", "1967-01-07", isDeceased = true, dod = "2020-04-29", wp = "Irrfan_Khan"),
        p("vikrant-massey", "Vikrant Massey", "Indian Film Actor", "Actor", "Mumbai, Maharashtra, India", "12th Fail, Mirzapur, A Death in the Gunj & Sector 36", "1987-04-03", wp = "Vikrant_Massey", ig = "vikrantmassey"),
        p("vijay-varma", "Vijay Varma", "Indian Film & Series Actor", "Actor", "Hyderabad / Mumbai, India", "Gully Boy, Darlings, Dahaad & IC 814", "1986-03-29", wp = "Vijay_Varma", ig = "itsvijayvarma"),
        p("jaideep-ahlawat", "Jaideep Ahlawat", "Indian Film & Series Actor", "Actor", "Rohtak / Mumbai, India", "Paatal Lok, Raazi, Jaane Jaan & Maharaj", "1980-02-08", wp = "Jaideep_Ahlawat", ig = "jaideepahlawat"),
        p("paresh-rawal", "Paresh Rawal", "Indian Actor & Comedian • Padma Shri", "Actor", "Mumbai, Maharashtra, India", "Hera Pheri (Babu Rao), OMG & Sardar", "1955-05-30", wp = "Paresh_Rawal"),
        p("rajpal-yadav", "Rajpal Yadav", "Indian Actor & Comedian", "Actor", "Shahjahanpur / Mumbai, India", "Bhool Bhulaiyaa, Chup Chup Ke, Hungama & Phir Hera Pheri", "1971-03-16", wp = "Rajpal_Yadav", ig = "rajpalofficial"),
        p("johnny-lever", "Johnny Lever", "Indian Comedian & Film Actor", "Actor", "Mumbai, Maharashtra, India", "Baazigar, Deewana Mastana, Golmaal & 300+ Hindi films", "1957-08-14", wp = "Johnny_Lever"),
        p("anupam-kher", "Anupam Kher", "Indian Veteran Actor • Padma Bhushan", "Actor", "Shimla / Mumbai, India", "Saaransh, DDLJ, A Wednesday & The Kashmir Files", "1955-03-07", wp = "Anupam_Kher", ig = "anupampkher"),
        p("riteish-deshmukh", "Riteish Deshmukh", "Indian Actor, Producer & Director", "Actor", "Latur / Mumbai, India", "Ek Villain, Housefull, Dhamaal & Ved (Marathi)", "1978-12-17", wp = "Riteish_Deshmukh", ig = "riteishd"),
        p("nana-patekar", "Nana Patekar", "Indian Actor & Filmmaker • Padma Shri", "Actor", "Mumbai / Pune, India", "Krantiveer, Prahaar, Welcome & Natsamrat", "1951-01-01", wp = "Nana_Patekar"),
        p("r-madhavan", "R. Madhavan", "Indian Actor & Filmmaker", "Actor", "Jamshedpur / Chennai / Mumbai, India", "3 Idiots, Rehnaa Hai Terre Dil Mein, Rocketry & Shaitaan", "1970-06-01", wp = "R._Madhavan", ig = "actormaddy"),
        p("sridevi", "Sridevi", "Indian Veteran Actress • Padma Shri", "Actor", "Chennai / Mumbai, India", "Mr. India, Chandni, Sadma, English Vinglish & Mom", "1963-08-13", isDeceased = true, dod = "2018-02-24", wp = "Sridevi"),
        p("rekha", "Rekha", "Indian Veteran Actress • Padma Shri", "Actor", "Chennai / Mumbai, India", "Umrao Jaan, Silsila, Khubsoorat & Muqaddar Ka Sikandar", "1954-10-10", wp = "Rekha"),

        // === SOUTH INDIAN, BHOJPURI, BENGALI & PUNJABI FILM STARS ===
        p("chiranjeevi", "Chiranjeevi", "Indian Actor • Megastar • Padma Vibhushan", "Actor", "Hyderabad, Telangana, India", "150+ Telugu films, Indra, Khaidi No. 150 & Sye Raa", "1955-08-22", wp = "Chiranjeevi", ig = "chiranjeevikonidela"),
        p("pawan-kalyan", "Pawan Kalyan", "Indian Actor & Deputy CM of Andhra Pradesh", "Politician", "Hyderabad / Vijayawada, India", "Gabbar Singh, Attarintiki Daredi & Jana Sena Party founder", "1971-09-02", wp = "Pawan_Kalyan"),
        p("nagarjuna", "Nagarjuna Akkineni", "Indian Actor & Producer", "Actor", "Hyderabad, Telangana, India", "Shiva, Manam, Annamayya & Bigg Boss Telugu host", "1959-08-29", wp = "Nagarjuna_(actor)"),
        p("nani", "Nani", "Indian Actor & Producer • Natural Star", "Actor", "Hyderabad, Telangana, India", "Eega, Jersey, Dasara, Hi Nanna & Saripodhaa Sanivaaram", "1984-02-24", wp = "Nani_(actor)", ig = "nameisnani"),
        p("ajith-kumar", "Ajith Kumar", "Indian Actor & Motor Racer", "Actor", "Chennai, Tamil Nadu, India", "Mankatha, Viswasam, Valimai, Thunivu & Padma Bhushan", "1971-05-01", wp = "Ajith_Kumar"),
        p("vikram", "Chiyaan Vikram", "Indian Actor • National Award Winner", "Actor", "Chennai, Tamil Nadu, India", "Anniyan, Sethu, I, Ponniyin Selvan & Thangalaan", "1966-04-17", wp = "Vikram_(actor)"),
        p("sivakarthikeyan", "Sivakarthikeyan", "Indian Actor, Singer & Producer", "Actor", "Chennai, Tamil Nadu, India", "Doctor, Don, Maaveeran & Amaran", "1985-02-17", wp = "Sivakarthikeyan", ig = "sivakarthikeyan"),
        p("vijay-sethupathi", "Vijay Sethupathi", "Indian Actor • Makkal Selvan", "Actor", "Chennai, Tamil Nadu, India", "Vikram Vedha, 96, Super Deluxe, Vikram, Jawan & Maharaja", "1978-01-16", wp = "Vijay_Sethupathi", ig = "actorvijaysethupathi"),
        p("karthi", "Karthi", "Indian Film Actor", "Actor", "Chennai, Tamil Nadu, India", "Kaithi, Ponniyin Selvan, Paruthiveeran & Meiyazhagan", "1977-05-25", wp = "Karthi", ig = "karthi_offl"),
        p("mammootty", "Mammootty", "Indian Actor • 3 National Film Awards", "Actor", "Kochi, Kerala, India", "400+ Malayalam films, Bramayugam & Padma Shri", "1951-09-07", wp = "Mammootty", ig = "mammootty"),
        p("puneeth-rajkumar", "Puneeth Rajkumar", "Indian Kannada Actor • Power Star", "Actor", "Bengaluru, Karnataka, India", "Appu, Raajakumara, James & Karnataka Ratna", "1975-03-17", isDeceased = true, dod = "2021-10-29", wp = "Puneeth_Rajkumar"),
        p("kiccha-sudeep", "Kiccha Sudeep", "Indian Actor, Director & Host", "Actor", "Shivamogga / Bengaluru, India", "Eega, Vikrant Rona, Max & Bigg Boss Kannada host", "1971-09-02", wp = "Sudeepa", ig = "kichchasudeepa"),
        p("trisha-krishnan", "Trisha Krishnan", "Indian Film Actress", "Actor", "Chennai, Tamil Nadu, India", "96, Vinnaithaandi Varuvaayaa, Ponniyin Selvan & Leo", "1983-05-04", wp = "Trisha_Krishnan", ig = "trishakrishnan"),
        p("anushka-shetty", "Anushka Shetty", "Indian Film Actress", "Actor", "Bengaluru / Hyderabad, India", "Baahubali (Devasena), Arundhati & Rudhramadevi", "1981-11-07", wp = "Anushka_Shetty", ig = "anushkashettyofficial"),
        p("keerthy-suresh", "Keerthy Suresh", "Indian Actress • National Award Winner", "Actor", "Chennai / Thiruvananthapuram, India", "Mahanati, Dasara, Sarkar & Baby John", "1992-10-17", wp = "Keerthy_Suresh", ig = "keerthysureshofficial"),
        p("kajal-aggarwal", "Kajal Aggarwal", "Indian Film Actress", "Actor", "Mumbai / Hyderabad, India", "Magadheera, Singham, Thuppakki & Mersal", "1985-06-19", wp = "Kajal_Aggarwal", ig = "kajalaggarwalofficial"),
        p("shruti-haasan", "Shruti Haasan", "Indian Actress & Singer", "Actor", "Chennai / Mumbai, India", "Gabbar Singh, Race Gurram, Krack & Salaar", "1986-01-28", wp = "Shruti_Haasan", ig = "shrutzhaasan"),
        p("pawan-singh", "Pawan Singh", "Indian Bhojpuri Singer & Actor • Power Star", "Artist", "Arrah, Bihar, India", "Lollypop Lagelu, Aayi Nai (Stree 2) & Bhojpuri blockbusters", "1986-01-05", wp = "Pawan_Singh", ig = "singhpawan999"),
        p("khesari-lal-yadav", "Khesari Lal Yadav", "Indian Bhojpuri Actor & Singer", "Artist", "Chhapra, Bihar, India", "Maal Bhetai Mela Me, Sangharsh & 100+ Bhojpuri films", "1986-03-15", wp = "Khesari_Lal_Yadav", ig = "khesari_yadav"),
        p("ravi-kishan", "Ravi Kishan", "Indian Actor & Member of Parliament (Gorakhpur)", "Actor", "Gorakhpur / Mumbai, India", "Bhojpuri & Hindi cinema, Laapataa Ladies & MP", "1969-07-17", wp = "Ravi_Kishan"),
        p("manoj-tiwari", "Manoj Tiwari", "Indian Singer, Actor & Member of Parliament", "Politician", "New Delhi / Bihar, India", "Bhojpuri cinema, Rinkiya Ke Papa & MP (North East Delhi)", "1971-02-01", wp = "Manoj_Tiwari"),
        p("nirahua", "Dinesh Lal Yadav (Nirahua)", "Indian Bhojpuri Actor, Singer & Politician", "Actor", "Ghazipur / Azamgarh, UP, India", "Nirahua Rickshawala & Nirahua Hindustani series", "1979-02-02", wp = "Dinesh_Lal_Yadav"),
        p("akshara-singh", "Akshara Singh", "Indian Bhojpuri Actress & Singer", "Actor", "Patna / Mumbai, India", "Satya, Tabadala, Bigg Boss OTT & hit Bhojpuri songs", "1993-08-30", wp = "Akshara_Singh", ig = "singhakshara"),
        p("prosenjit-chatterjee", "Prosenjit Chatterjee", "Indian Bengali Actor & Producer", "Actor", "Kolkata, West Bengal, India", "300+ Bengali films, Autograph, Moner Manush & Jubilee", "1962-09-30", wp = "Prosenjit_Chatterjee"),
        p("dev-adhikari", "Dev (Deepak Adhikari)", "Indian Bengali Actor, Producer & MP", "Actor", "Kolkata, West Bengal, India", "Chander Pahar, Tonic, Projapoti & Khadaan", "1982-12-25", wp = "Dev_(Bengali_actor)"),
        p("gippy-grewal", "Gippy Grewal", "Indian Punjabi Actor, Singer & Director", "Actor", "Ludhiana / Chandigarh, India", "Carry On Jatta series, Ardaas & Angreji Beat", "1983-01-02", wp = "Gippy_Grewal", ig = "gippygrewal"),
        p("ammy-virk", "Ammy Virk", "Indian Punjabi Singer & Actor", "Actor", "Nabha, Punjab, India", "Qismat, 83, Bad Newz & Khel Khel Mein", "1992-05-11", wp = "Ammy_Virk", ig = "ammyvirk"),
        p("sonam-bajwa", "Sonam Bajwa", "Indian Punjabi & Hindi Film Actress", "Actor", "Nanakmatta / Chandigarh, India", "Carry On Jatta 3, Honsla Rakh, Godday Godday Chaa & Baaghi 4", "1989-08-16", wp = "Sonam_Bajwa", ig = "sonambajwa"),
        p("neeru-bajwa", "Neeru Bajwa", "Indo-Canadian Punjabi Film Actress", "Actor", "Surrey / Chandigarh", "Jatt & Juliet series, Shadaa & Kali Jotta", "1980-08-26", nationality = "Canadian", wp = "Neeru_Bajwa", ig = "neerubajwa"),

        // === HOLLYWOOD & GLOBAL FILM STARS ===
        p("brad-pitt", "Brad Pitt", "American Actor & Producer • 2 Academy Awards", "Actor", "Los Angeles, US", "Fight Club, Troy, Once Upon a Time in Hollywood & F1", "1963-12-18", nationality = "American", wp = "Brad_Pitt"),
        p("johnny-depp", "Johnny Depp", "American Actor & Musician", "Actor", "Los Angeles, US", "Pirates of the Caribbean (Jack Sparrow) & Edward Scissorhands", "1963-06-09", nationality = "American", wp = "Johnny_Depp", ig = "johnnydepp"),
        p("will-smith", "Will Smith", "American Actor & Rapper • Academy Award Winner", "Actor", "Los Angeles, US", "Men in Black, The Pursuit of Happyness, Bad Boys & King Richard", "1968-09-25", nationality = "American", wp = "Will_Smith", ig = "willsmith"),
        p("chris-evans", "Chris Evans", "American Actor • Captain America", "Actor", "Boston / Los Angeles, US", "Captain America (MCU), Avengers & Knives Out", "1981-06-13", nationality = "American", wp = "Chris_Evans_(actor)"),
        p("cillian-murphy", "Cillian Murphy", "Irish Actor • Academy Award Winner", "Actor", "Dublin, Ireland", "Peaky Blinders (Thomas Shelby), Oppenheimer & Inception", "1976-05-25", nationality = "Irish", wp = "Cillian_Murphy"),
        p("ryan-reynolds", "Ryan Reynolds", "Canadian-American Actor & Producer", "Actor", "New York City, US", "Deadpool, Deadpool & Wolverine, Free Guy & Wrexham AFC", "1976-10-23", nationality = "Canadian-American", wp = "Ryan_Reynolds", ig = "vancityreynolds"),
        p("hugh-jackman", "Hugh Jackman", "Australian Actor & Singer • Wolverine", "Actor", "Sydney / New York", "Wolverine (X-Men), Logan, The Greatest Showman & Deadpool & Wolverine", "1968-10-12", nationality = "Australian", wp = "Hugh_Jackman", ig = "thehughjackman"),
        p("henry-cavill", "Henry Cavill", "British Actor • Superman & The Witcher", "Actor", "London, UK", "Man of Steel, The Witcher & Mission: Impossible – Fallout", "1983-05-05", nationality = "British", wp = "Henry_Cavill", ig = "henrycavill"),
        p("margot-robbie", "Margot Robbie", "Australian Actress & Producer", "Actor", "Los Angeles, US", "Barbie, The Wolf of Wall Street & Suicide Squad (Harley Quinn)", "1990-07-02", nationality = "Australian", wp = "Margot_Robbie"),
        p("emma-watson", "Emma Watson", "English Actress & Activist", "Actor", "London / Oxford, UK", "Harry Potter (Hermione Granger), Beauty and the Beast & Little Women", "1990-04-15", nationality = "British", wp = "Emma_Watson", ig = "emmawatson"),
        p("daniel-radcliffe", "Daniel Radcliffe", "English Actor • Tony Award Winner", "Actor", "London, UK", "Harry Potter film series, Now You See Me 2 & Merrily We Roll Along", "1989-07-23", nationality = "British", wp = "Daniel_Radcliffe"),
        p("jason-statham", "Jason Statham", "English Action Film Actor", "Actor", "London / Los Angeles", "The Transporter, Fast & Furious, The Meg & The Beekeeper", "1967-07-26", nationality = "British", wp = "Jason_Statham", ig = "jasonstatham"),
        p("vin-diesel", "Vin Diesel", "American Actor & Producer", "Actor", "Los Angeles, US", "Fast & Furious (Dominic Toretto), Riddick & Groot (MCU)", "1967-07-18", nationality = "American", wp = "Vin_Diesel", ig = "vindiesel"),
        p("jackie-chan", "Jackie Chan", "Hong Kong Martial Artist, Actor & Director", "Actor", "Hong Kong", "Rush Hour, Police Story, Drunken Master & Honorary Oscar", "1954-04-07", nationality = "Hong Kong / Chinese", wp = "Jackie_Chan", ig = "jackiechan")
    )
}
