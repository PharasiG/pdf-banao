# Hindi words to check

Task 5.1 (Milestone 5). Every text of PDF Banao, in English and in Hindi. A Hindi speaker please reads
each Hindi line and checks:

- It says the same as the English.
- It is simple, everyday Hindi that a 55–60-year-old understands at once (no difficult or bookish words).
- "PDF", "WhatsApp", "kB" and "MB" stay in English letters (PRD §7).

The app fills in **[number]** (a number, like 3) and **[…]** (a name or a size, like "Bills.pdf" or
"200 kB"). **(1)** is the line for one, **(2+)** for two or more.

To answer: send the line numbers with a better Hindi (for example "57: ..."), or "all fine".
Then the `TODO review` marks come out of `core/ui/src/main/res/values-hi/strings.xml`.
This list was made from the app's text files on 16 Nov 2026; those files stay the real source.

| # | English | Hindi | Where / note |
|---|---|---|---|
| 1 | PDF Banao | PDF बनाओ |  |
| 2 | Back | वापस | Shared |
| 3 | Cancel | रद्द करें |  |
| 4 | Delete | हटाएँ |  |
| 5 | Settings | सेटिंग |  |
| 6 | Page [number 1] of [number 2] | [number 2] में से पेज [number 1] | Progress screen. [number 1] = the page being worked on, [number 2] = all pages. Example: "Page 7 of 30" |
| 7 | Making your PDF… | आपकी PDF बन रही है… |  |
| 8 | Delete this PDF? | यह PDF हटाएँ? | Asking before deleting a PDF |
| 9 | It will be deleted from your phone. You can't get it back. | यह आपके फ़ोन से हट जाएगी। इसे वापस नहीं ला सकते। |  |
| 10 | Photos to PDF | फ़ोटो से PDF | Home screen |
| 11 | Pick photos from your phone | फ़ोन से फ़ोटो चुनें |  |
| 12 | Scan with camera | कैमरे से स्कैन करें |  |
| 13 | Take photos of paper | कागज़ की फ़ोटो लें |  |
| 14 | My PDFs | मेरी PDF |  |
| 15 | See your PDFs | अपनी PDF देखें |  |
| 16 | Recent PDFs | हाल की PDF |  |
| 17 | No PDFs yet. Tap “Photos to PDF” to make your first one. | अभी कोई PDF नहीं है। अपनी पहली PDF बनाने के लिए “फ़ोटो से PDF” दबाएँ। |  |
| 18 | Tools | टूल |  |
| 19 | (1) %d page<br>(2+) %d pages | (1) %d पेज<br>(2+) %d पेज | Screen title. %d = how many pages. Example: "12 pages" |
| 20 | Tap a page to turn, crop, move or delete it. You can also hold a page and drag it. | पेज घुमाने, क्रॉप करने, जगह बदलने या हटाने के लिए उस पर टैप करें। आप पेज को दबाकर खींच भी सकते हैं। | Help text above the pages |
| 21 | No pages left. Tap “Add more” to pick photos. | कोई पेज नहीं बचा। फ़ोटो चुनने के लिए “और जोड़ें” दबाएँ। | Shown when the user deleted every page |
| 22 | Page [number] | पेज [number] | A page's number. [number] = the page number. Example: "Page 3" |
| 23 | (1) A PDF can have up to [number] page. The other photos were not added.<br>(2+) A PDF can have up to [number] pages. The other photos were not added. | (1) एक PDF में ज़्यादा से ज़्यादा [number] पेज हो सकता है। बाकी फ़ोटो नहीं जोड़ी गईं।<br>(2+) एक PDF में ज़्यादा से ज़्यादा [number] पेज हो सकते हैं। बाकी फ़ोटो नहीं जोड़ी गईं। | Shown when more photos came in than a PDF can have. [number] = the limit (always 100). |
| 24 | Add more | और जोड़ें | Button at the bottom that opens the photo picker to add more pages |
| 25 | Move to page [number] | पेज [number] पर ले जाएँ | Page options, after tapping a page. [number] = the page number it moves to. |
| 26 | Turn right | दाईं ओर घुमाएँ |  |
| 27 | Crop | क्रॉप करें |  |
| 28 | Crop page [number] | पेज [number] क्रॉप करें | Title of the crop screen. [number] = the page number. Example: "Crop page 3" |
| 29 | Whole page | पूरा पेज | Button on the crop screen that puts the frame back around the whole photo |
| 30 | Done | हो गया |  |
| 31 | Colours | रंग | The page's colour filter (PRD F3) |
| 32 | Original | असली |  |
| 33 | Black & white | काला-सफ़ेद |  |
| 34 | Grey | ग्रे |  |
| 35 | Use for all pages | सभी पेज पर लगाएँ | Gives every page the colour filter chosen for this one |
| 36 | Replace photo | फ़ोटो बदलें | Picks a different photo for this page |
| 37 | Delete page | पेज हटाएँ |  |
| 38 | Page [number] deleted | पेज [number] हटाया गया | Short note after deleting a page, with an Undo button. [number] = the page number, not a count (so Lint's plural warning doesn't apply). |
| 39 | Undo | वापस लाएँ |  |
| 40 | Make PDF | PDF बनाएँ | The big button at the bottom that makes one PDF from all the photos |
| 41 | Name your PDF | अपनी PDF का नाम रखें | Name dialog, opened by "Make PDF" (PRD F5). The confirm button uses make_pdf, the other cancel. |
| 42 | PDF name | PDF का नाम | Label of the box with the name |
| 43 | To save your PDF, PDF Banao needs permission to store files. Tap Make PDF and choose Allow, or allow it in Settings. | आपकी PDF सेव करने के लिए PDF बनाओ को फ़ाइलें रखने की अनुमति चाहिए। PDF बनाएँ दबाएँ और अनुमति दें चुनें, या सेटिंग में अनुमति दें। | Android 8 and 9 only, after the user said no to saving files. The note has a "Settings" button. |
| 44 | Your PDF is saved | आपकी PDF सेव हो गई | Done screen, after the PDF is saved (PRD F6) |
| 45 | (1) [number 1] page · [… 2]<br>(2+) [number 1] pages · [… 2] | (1) [number 1] पेज · [… 2]<br>(2+) [number 1] पेज · [… 2] | Under the PDF's name. [number 1] = pages, [… 2] = file size. Example: "12 pages · 2.4 MB" |
| 46 | Saved in Documents › PDF Banao | Documents › PDF Banao फ़ोल्डर में सेव हुई | Where to find the PDF in the Files app. "Documents" and "PDF Banao" are the real folder names. |
| 47 | Share on WhatsApp | WhatsApp पर भेजें | Buttons. Each one does one thing with the PDF. |
| 48 | Share on WhatsApp Business | WhatsApp Business पर भेजें |  |
| 49 | Share | शेयर करें |  |
| 50 | Share PDF | PDF शेयर करें | Title of Android's share menu |
| 51 | Open | खोलें |  |
| 52 | Save as | इस जगह सेव करें | Opens Android's "save to" screen, to put a copy anywhere (PRD §7: not "Export") |
| 53 | Saving… | सेव हो रही है… | The Save as button while the copy is being made |
| 54 | Print | प्रिंट करें |  |
| 55 | Make another PDF | एक और PDF बनाएँ |  |
| 56 | A copy of your PDF was saved. | आपकी PDF की एक कॉपी सेव हो गई। | Short notes at the bottom of the Done screen |
| 57 | Options | विकल्प | PDF options (PRD F4): a button in the Arrange pages screen's top bar opens them |
| 58 | PDF options | PDF के विकल्प |  |
| 59 | Page size | पेज का साइज़ |  |
| 60 | Letter | लेटर |  |
| 61 | Legal | लीगल |  |
| 62 | Same as photo | फ़ोटो जितना |  |
| 63 | Margin | किनारा |  |
| 64 | None | कोई नहीं |  |
| 65 | Small | छोटा |  |
| 66 | Big | बड़ा |  |
| 67 | Quality | क्वालिटी |  |
| 68 | High | ऊँची |  |
| 69 | Medium | बीच की |  |
| 70 | Small file | छोटी फ़ाइल |  |
| 71 | Size limit | साइज़ की सीमा | The most the PDF may weigh, for upload forms that say "under 200 KB" |
| 72 | No limit | कोई सीमा नहीं |  |
| 73 | About […] | लगभग […] | The PDF's estimated size. […] = a file size. Example: "About 2.4 MB" |
| 74 | Working out the size… | साइज़ का अंदाज़ा लग रहा है… |  |
| 75 | It will be made smaller to fit under […]. | इसे […] से कम करने के लिए छोटा किया जाएगा। | Under the estimate, when it is over the size limit. […] = the limit, like "200 kB". |
| 76 | Making it fit under […] | […] से कम किया जा रहा है | Progress screen, with a size limit. […] = the limit, like "200 kB". |
| 77 | Making it fit under [… 1] (try [number 2]) | [… 1] से कम किया जा रहा है (कोशिश [number 2]) | The same, when the app tries again. [… 1] = the limit, [number 2] = which try (2, 3 …). |
| 78 | Scanning isn't available | स्कैन नहीं हो सकता | Scan with camera (PRD F2). Shown when Google Play services is missing or too old. |
| 79 | Scanning needs Google Play services, which is missing or too old on this phone. You can pick photos of your papers from the gallery instead. | स्कैन करने के लिए Google Play services चाहिए, जो इस फ़ोन में नहीं है या बहुत पुराना है। आप गैलरी से अपने कागज़ों की फ़ोटो चुन सकते हैं। |  |
| 80 | Pick from gallery | गैलरी से चुनें |  |
| 81 | Photos from gallery | गैलरी से फ़ोटो | "Add more" on the Arrange pages screen: where the new pages come from |
| 82 | Phone storage is full. Delete some files and try again. | फ़ोन की मेमोरी भरी है। कुछ फ़ाइलें हटाकर फिर कोशिश करें। | Problems (docs/ARCHITECTURE.md §7). Each one says what to do next. |
| 83 | A file could not be opened. It may have been moved or deleted. Please pick it again. | एक फ़ाइल नहीं खुल सकी। हो सकता है वह हटा दी गई हो या कहीं और रख दी गई हो। कृपया उसे फिर से चुनें। |  |
| 84 | A photo could not be read. It may be damaged. Please pick a different photo. | एक फ़ोटो पढ़ी नहीं जा सकी। हो सकता है वह खराब हो। कृपया कोई दूसरी फ़ोटो चुनें। |  |
| 85 | This is too big for your phone. Close other apps and try again, or use fewer pages. | यह आपके फ़ोन के लिए बहुत बड़ा है। दूसरे ऐप बंद करके फिर से कोशिश करें, या कम पेज लें। | Changed in task 5.4 |
| 86 | Could not reach [… 1]. Smallest possible: [… 2]. Choose a bigger size limit, Black & white, or fewer pages. | [… 1] तक छोटा नहीं हो सका। सबसे छोटा: [… 2]। बड़ी सीमा चुनें, काला-सफ़ेद चुनें, या कम पेज लें। | [… 1] = the size limit, [… 2] = the smallest the PDF can be. Example: 200 kB and 260 kB |
| 87 | Could not reach [… 1]. Smallest possible: [… 2]. Choose a bigger size. | [… 1] तक छोटा नहीं हो सका। सबसे छोटा: [… 2]। बड़ा साइज़ चुनें। | Make PDF smaller could not reach the size. [… 1] = the size asked for, [… 2] = the smallest it got. |
| 88 | This PDF can’t be made smaller this way. Try “Much smaller”. | इस तरीके से यह PDF छोटी नहीं हो सकती। “बहुत छोटा” आज़माएँ। | Make PDF smaller could not make the PDF smaller with "Less smaller" or "Medium" |
| 89 | This PDF is already as small as it can be. You can use it as it is. | यह PDF पहले से ही जितनी हो सकती है उतनी छोटी है। आप इसे ऐसे ही इस्तेमाल कर सकते हैं। | Make PDF smaller could not make the PDF smaller at all |
| 90 | This PDF is locked with a password. First remove its password with “Remove password”. | यह PDF पासवर्ड से लॉक है। पहले “पासवर्ड हटाएँ” से इसका पासवर्ड हटाएँ। | Changed in task 5.4; shown in a tool |
| 91 | That password isn’t right. Please check it and try again. | यह पासवर्ड सही नहीं है। जाँचकर फिर से कोशिश करें। |  |
| 92 | This password can’t be used for a PDF. Please choose another one. | यह पासवर्ड PDF के लिए इस्तेमाल नहीं हो सकता। कृपया कोई दूसरा पासवर्ड चुनें। | Lock with password: PDF passwords can't have some characters, like Urdu letters mixed with English ones |
| 93 | This file can’t be opened. It may be damaged, or it may not be a PDF. Ask for the PDF again, or pick another one. | यह फ़ाइल नहीं खुल सकती। हो सकता है यह खराब हो, या PDF न हो। PDF फिर से मँगवाएँ, या कोई दूसरी चुनें। | Changed in task 5.4 |
| 94 | Something went wrong. Please try again. | कुछ गड़बड़ हुई। फिर से कोशिश करें। |  |
| 95 | ID card | ID कार्ड | Tool names, used on Home and later on the Tools screen |
| 96 | Make PDF smaller | PDF छोटा करें |  |
| 97 | Join PDFs | PDF जोड़ें |  |
| 98 | Take out pages | पेज अलग करें |  |
| 99 | Arrange PDF pages | PDF के पेज ठीक करें |  |
| 100 | PDF to photos | PDF से फ़ोटो |  |
| 101 | Lock with password | पासवर्ड से लॉक करें |  |
| 102 | Remove password | पासवर्ड हटाएँ |  |
| 103 | Add the front and the back of the card. Both go on one A4 page at the card’s real size, ready to print. | कार्ड का आगे और पीछे का हिस्सा जोड़ें। दोनों एक A4 पेज पर कार्ड के असली साइज़ में आएँगे, प्रिंट के लिए तैयार। | Help text at the top of the screen |
| 104 | Front side | आगे का हिस्सा | Title of the box for the card's front |
| 105 | Back side | पीछे का हिस्सा | Title of the box for the card's back |
| 106 | Leave it empty if the back has nothing on it. | अगर पीछे कुछ नहीं लिखा है, तो इसे खाली छोड़ दें। | Under "Back side" while it is empty: the PDF can be made with the front only |
| 107 | Photo from gallery | गैलरी से फ़ोटो | Button: pick this side's photo from the gallery |
| 108 | Change | बदलें | Button that opens a small menu to change or remove this side's photo |
| 109 | Remove | हटाएँ | In the Change menu: takes this side off the page |
| 110 | Crop front side | आगे का हिस्सा क्रॉप करें | Title of the crop screen for the front |
| 111 | Crop back side | पीछे का हिस्सा क्रॉप करें | Title of the crop screen for the back |
| 112 | How the page looks | पेज ऐसा दिखेगा | Heading above the small picture of the page |
| 113 | The A4 page with the card on it | A4 पेज, जिस पर कार्ड है | For TalkBack: the small picture of the page |
| 114 | Make bigger | बड़ा करें | Switch: the card bigger than its real size, for easier reading |
| 115 | Easier to read. The card won’t print at its real size. | पढ़ने में आसान। कार्ड असली साइज़ में प्रिंट नहीं होगा। | Under "Make bigger" |
| 116 | Language | भाषा | Heading of the language choices |
| 117 | Theme | थीम | Heading of the light/dark choices |
| 118 | Follow phone | फ़ोन जैसा | Theme choice: light or dark, as the phone is set (PRD F18: "Follow phone") |
| 119 | Light | लाइट |  |
| 120 | Dark | डार्क |  |
| 121 | New PDFs | नई PDF | Heading of the options every new PDF starts with |
| 122 | Every new PDF starts with these. You can still change them for one PDF in Options. | हर नई PDF इन्हीं से शुरू होगी। किसी एक PDF के लिए आप इन्हें विकल्प में बदल सकते हैं। | Under "New PDFs" |
| 123 | Leave without making the PDF? | PDF बनाए बिना बाहर निकलें? | Asked when Back would throw away the photos the user added (Arrange pages, ID card) |
| 124 | The photos you added will not be kept. | आपकी जोड़ी गई फ़ोटो नहीं रहेंगी। |  |
| 125 | Stay | रुकें | The main button: stay on the screen and keep the photos |
| 126 | Leave | बाहर निकलें | Leave the screen; the photos are not kept |
| 127 | Search by name | नाम से खोजें | The search box's grey text, and its name for TalkBack |
| 128 | Clear search | खोज हटाएँ | For TalkBack: the ✕ that empties the search box |
| 129 | Newest first | सबसे नई पहले | The order of the list, shown on the button that changes it |
| 130 | By name (A to Z) | नाम से (A से Z) |  |
| 131 | Biggest first | सबसे बड़ी पहले |  |
| 132 | No PDFs yet. Tap “Open a PDF” to find one on your phone, or make one from photos on the Home screen. | अभी कोई PDF नहीं है। फ़ोन से PDF ढूँढने के लिए “PDF खोलें” दबाएँ, या होम स्क्रीन पर फ़ोटो से PDF बनाएँ। | Shown while the list is empty. Changed in task 5.5 |
| 133 | No PDF has “[…]” in its name. Check the spelling, or type fewer letters. | किसी PDF के नाम में “[…]” नहीं है। स्पेलिंग जाँचें, या कम अक्षर लिखें। | Shown when no name has the searched words. […] = what the user typed. Changed in task 5.5 |
| 134 | More for […] | […] के लिए और विकल्प | For TalkBack: the ⋮ button on a PDF's row. […] = the PDF's name. |
| 135 | Change name | नाम बदलें | Menu item and dialog title (PRD §7: "Change name", not "Rename") |
| 136 | Details | जानकारी | Menu item: the PDF's details |
| 137 | Save | सेव करें | Button that saves the new name |
| 138 | Close | बंद करें | Button that closes the details |
| 139 | Made on […] | […] को बनाई गई | In the details: when the PDF was made. […] = the date, like "12 Nov 2026". |
| 140 | “[…]” will be deleted from your phone. You can’t get it back. | “[…]” आपके फ़ोन से हट जाएगी। इसे वापस नहीं ला सकते। | Asked before deleting one PDF. […] = its name. |
| 141 | (1) Delete [number] PDF?<br>(2+) Delete [number] PDFs? | (1) [number] PDF हटाएँ?<br>(2+) [number] PDF हटाएँ? | Asked before deleting several PDFs. [number] = how many. |
| 142 | They will be deleted from your phone. You can’t get them back. | ये आपके फ़ोन से हट जाएँगी। इन्हें वापस नहीं ला सकते। | Asked before deleting several PDFs (always 2 or more) |
| 143 | (1) [number] PDF deleted<br>(2+) [number] PDFs deleted | (1) [number] PDF हटाई गई<br>(2+) [number] PDF हटाई गईं | Note after deleting. [number] = how many. |
| 144 | (1) [number] selected<br>(2+) [number] selected | (1) [number] चुनी गई<br>(2+) [number] चुनी गईं | Title while choosing several PDFs. [number] = how many are chosen. |
| 145 | Stop selecting | चुनना बंद करें | For TalkBack: the ✕ that stops choosing several PDFs |
| 146 | Share PDFs | PDF शेयर करें | Title of Android's share menu for several PDFs |
| 147 | Open a PDF | PDF खोलें | Big button at the bottom of My PDFs: pick a PDF on the phone to open and keep in the list |
| 148 | Locked · […] | लॉक है · […] | Instead of pages, for a locked PDF whose pages can't be counted. […] = file size. |
| 149 | Added on […] | […] को जोड़ी गई | In the details of a PDF opened from elsewhere: when it was added. […] = the date. |
| 150 | Remove from list | सूची से हटाएँ | Menu item for a PDF opened from elsewhere: it leaves the list, its file stays |
| 151 | Remove | हटाएँ | Button in the question below |
| 152 | Remove from My PDFs? | मेरी PDF से हटाएँ? | Asked before removing one PDF opened from elsewhere from the list |
| 153 | “[…]” stays on your phone. It is only taken off this list. | “[…]” आपके फ़ोन में रहेगी। यह सिर्फ़ इस सूची से हटेगी। | […] = the PDF's name |
| 154 | (1) Remove [number] PDF from My PDFs?<br>(2+) Remove [number] PDFs from My PDFs? | (1) [number] PDF मेरी PDF से हटाएँ?<br>(2+) [number] PDF मेरी PDF से हटाएँ? | Asked before removing several PDFs opened from elsewhere. [number] = how many. |
| 155 | The files stay on your phone. They are only taken off this list. | फ़ाइलें आपके फ़ोन में रहेंगी। ये सिर्फ़ इस सूची से हटेंगी। |  |
| 156 | The PDFs made in this app will be deleted from your phone. You can’t get them back. The PDFs you opened from elsewhere stay on your phone. | इस ऐप में बनी PDF आपके फ़ोन से हट जाएँगी। इन्हें वापस नहीं ला सकते। दूसरी जगह से खोली गई PDF आपके फ़ोन में रहेंगी। | Asked before deleting several PDFs, some made in the app and some opened from elsewhere |
| 157 | (1) [number] PDF removed from My PDFs<br>(2+) [number] PDFs removed from My PDFs | (1) [number] PDF मेरी PDF से हटाई गई<br>(2+) [number] PDF मेरी PDF से हटाई गईं | Note after removing PDFs opened from elsewhere. [number] = how many. |
| 158 | Opening your PDF… | आपकी PDF खुल रही है… | Shown while the PDF opens |
| 159 | This PDF is locked | यह PDF लॉक है | Title of the question for a locked PDF's password |
| 160 | Type its password to open it. | खोलने के लिए इसका पासवर्ड लिखें। |  |
| 161 | Password | पासवर्ड | The password box (also used later by Lock and Unlock) |
| 162 | Show | दिखाएँ | Button in the password box that shows or hides the typed password |
| 163 | Hide | छिपाएँ |  |
| 164 | Go to page | पेज पर जाएँ | The page number button at the bottom opens this; also its title |
| 165 | Page number | पेज नंबर | The box in "Go to page" |
| 166 | From 1 to [number] | 1 से [number] तक | Under the box. [number] = how many pages the PDF has. |
| 167 | Go | जाएँ | Button that goes to the typed page |
| 168 | PDF | PDF | The top bar's title for a PDF whose name another app didn't give |
| 169 | Work in progress | चल रहा काम | Its name in the phone's notification settings |
| 170 | Working on your PDF | आपकी PDF पर काम चल रहा है |  |
| 171 | It keeps going while you use other apps. | दूसरे ऐप इस्तेमाल करते समय भी यह चलता रहेगा। |  |
| 172 | Pick a PDF | एक PDF चुनें | Heading for a tool that works on one PDF |
| 173 | Pick the PDFs | PDF चुनें | Heading for Join PDFs |
| 174 | (1) Tap at least [number] PDF, then tap Next.<br>(2+) Tap at least [number] PDFs, then tap Next. | (1) कम से कम [number] PDF पर टैप करें, फिर “आगे” दबाएँ।<br>(2+) कम से कम [number] PDF पर टैप करें, फिर “आगे” दबाएँ। | Under it. [number] = the fewest PDFs to pick (2). |
| 175 | Pick from your phone | फ़ोन से चुनें | Big button: pick a PDF that isn't in My PDFs, anywhere on the phone |
| 176 | Your PDFs | आपकी PDF | Heading over the PDFs in My PDFs |
| 177 | No PDFs in the app yet. Tap “Pick from your phone” to find one. | ऐप में अभी कोई PDF नहीं है। ढूँढने के लिए “फ़ोन से चुनें” दबाएँ। |  |
| 178 | “[…]” is locked. First remove its password with “Remove password”. | “[…]” लॉक है। पहले “पासवर्ड हटाएँ” से इसका पासवर्ड हटाएँ। | A locked PDF was tapped in a tool that can't use it. […] = its name. |
| 179 | “[…]” already has a password. To change it, first remove it with “Remove password”. | “[…]” पर पहले से पासवर्ड है। इसे बदलने के लिए पहले “पासवर्ड हटाएँ” से इसका पासवर्ड हटाएँ। | Lock with password: a PDF that already has a password was tapped. […] = its name. |
| 180 | “[…]” has no password. It already opens without one. | “[…]” पर कोई पासवर्ड नहीं है। यह बिना पासवर्ड के ही खुलती है। | Remove password: a PDF without a password was picked. […] = its name. |
| 181 | Pick a locked PDF | लॉक PDF चुनें | Remove password: the heading, and the heading over the locked PDFs in My PDFs |
| 182 | Your locked PDFs | आपकी लॉक PDF |  |
| 183 | No locked PDFs in the app. Tap “Pick from your phone” to find one. | ऐप में कोई लॉक PDF नहीं है। ढूँढने के लिए “फ़ोन से चुनें” दबाएँ। |  |
| 184 | Next | आगे | Button: go on to the next step |
| 185 | Add | जोड़ें | Instead of Next, when picking more PDFs for Join ("Add PDFs") |
| 186 | (1) The joined PDF will have [number] page.<br>(2+) The joined PDF will have [number] pages. | (1) जुड़ी हुई PDF में [number] पेज होगा।<br>(2+) जुड़ी हुई PDF में [number] पेज होंगे। | At the top. [number] = how many pages the joined PDF will have. |
| 187 | Add at least 2 PDFs or photos. | कम से कम 2 PDF या फ़ोटो डालें। | At the top while there are fewer than 2 things to join |
| 188 | Tap a PDF to move or remove it. You can also hold it and drag it. | किसी PDF को ऊपर-नीचे करने या हटाने के लिए उस पर टैप करें। आप उसे दबाकर खींच भी सकते हैं। |  |
| 189 | Photo | फ़ोटो | A photo in the list; it becomes one page |
| 190 | Add PDFs | और PDF डालें |  |
| 191 | Add photos | फ़ोटो डालें |  |
| 192 | Joining your PDFs… | आपकी PDF जोड़ी जा रही हैं… | Progress screen title |
| 193 | Move up | ऊपर ले जाएँ | Menu items: change the order |
| 194 | Move down | नीचे ले जाएँ |  |
| 195 | Tap the pages you want in the new PDF. | नई PDF में जो पेज चाहिए, उन पर टैप करें। | Take out pages (PRD F13). The title is "tool_take_out_pages". |
| 196 | (1) The page becomes its own PDF.<br>(2+) Each of the [number] pages becomes its own PDF. | (1) [number] पेज अपनी अलग PDF बनेगा।<br>(2+) सभी [number] पेज अपनी-अपनी अलग PDF बनेंगे। | When each page becomes its own PDF. [number] = how many pages. |
| 197 | (1) Every page becomes its own PDF.<br>(2+) Every [number] pages become one new PDF. | (1) हर [number] पेज से एक नई PDF बनेगी।<br>(2+) हर [number] पेज से एक नई PDF बनेगी। | When every few pages become one PDF. [number] = pages in each. |
| 198 | Save pages as a new PDF | पेज नई PDF में सेव करें | The big button before any page is tapped (it doesn't work yet) |
| 199 | (1) Save [number] page as a new PDF<br>(2+) Save [number] pages as a new PDF | (1) [number] पेज नई PDF में सेव करें<br>(2+) [number] पेज नई PDF में सेव करें | The big button. [number] = how many pages are tapped. |
| 200 | (1) Make [number] PDF<br>(2+) Make [number] PDFs | (1) [number] PDF बनाएँ<br>(2+) [number] PDF बनाएँ | The big button for the other ways. [number] = how many PDFs it makes. |
| 201 | Taking out pages… | पेज अलग किए जा रहे हैं… | Progress screen title |
| 202 | How to take out pages | पेज कैसे अलग करें | Options: the title and the three ways |
| 203 | The pages I tap, as one new PDF | जिन पेज पर मैं टैप करूँ, उनकी एक नई PDF |  |
| 204 | Each page as its own PDF | हर पेज की अलग PDF |  |
| 205 | One PDF for every few pages | कुछ-कुछ पेज की एक PDF |  |
| 206 | Pages in each PDF | हर PDF में पेज |  |
| 207 | Fewer pages in each PDF | हर PDF में कम पेज | For TalkBack: the − and + buttons |
| 208 | More pages in each PDF | हर PDF में ज़्यादा पेज |  |
| 209 | (1) Your [number] PDF is saved<br>(2+) Your [number] PDFs are saved | (1) आपकी [number] PDF सेव हो गई<br>(2+) आपकी [number] PDF सेव हो गईं | After a tool made several PDFs. [number] = how many. |
| 210 | Share all | सब शेयर करें |  |
| 211 | Saved in Documents › PDF Banao | Documents › PDF Banao फ़ोल्डर में सेव हुईं | Where several new PDFs are (like done_saved_in, which is for one: Hindi needs another verb form) |
| 212 | Tap a page to turn, move or delete it. You can also hold a page and drag it. | पेज घुमाने, जगह बदलने या हटाने के लिए उस पर टैप करें। आप पेज को दबाकर खींच भी सकते हैं। | Arrange PDF pages (PRD F14). The title is "tool_arrange_pages"; the add button is "join_add_photos". |
| 213 | No pages left. Tap “Add photos” to add pages. | कोई पेज नहीं बचा। पेज जोड़ने के लिए “फ़ोटो डालें” दबाएँ। | Shown when the user deleted every page |
| 214 | Save as a new PDF | नई PDF के रूप में सेव करें | The big button. The PDF itself doesn't change. |
| 215 | Making the new PDF… | नई PDF बन रही है… | Progress screen title |
| 216 | Leave without saving? | सेव किए बिना बाहर निकलें? | Asked when Back would throw away the changes to the pages. Buttons: leave_stay, leave_leave. |
| 217 | The PDF stays as it was. Your changes will not be kept. | PDF पहले जैसी ही रहेगी। आपके बदलाव नहीं रहेंगे। |  |
| 218 | How much smaller? | कितना छोटा करें? | Heading over the three levels |
| 219 | Less smaller | थोड़ा छोटा | The three levels (PRD F11), each with a line under it that says what it is good for |
| 220 | Best quality. Good for printing. | सबसे अच्छी क्वालिटी। प्रिंट के लिए अच्छा। |  |
| 221 | Medium | मध्यम |  |
| 222 | Good quality. Good for WhatsApp and email. | अच्छी क्वालिटी। WhatsApp और ईमेल के लिए अच्छा। |  |
| 223 | Much smaller | बहुत छोटा |  |
| 224 | Smallest file. Photos look less sharp. | सबसे छोटी फ़ाइल। फ़ोटो कम साफ़ दिखेंगी। |  |
| 225 | Or make it fit under a size | या किसी साइज़ से कम करें | Heading over the size limits |
| 226 | For forms and websites that ask for a size, like “under 200 KB”. | उन फ़ॉर्म और वेबसाइट के लिए जो साइज़ बताती हैं, जैसे “200 KB से कम”। |  |
| 227 | Under […] | […] से कम | A size limit. […] = a size, like "200 kB". |
| 228 | Other size | दूसरा साइज़ | The size limit the user types |
| 229 | Size | साइज़ | The box for that size; kB or MB is chosen next to it |
| 230 | Type the size, like 300. | साइज़ लिखें, जैसे 300। | Under the box while it is empty |
| 231 | This PDF is already under […]. You can use it as it is. | यह PDF पहले से ही […] से कम है। आप इसे ऐसे ही इस्तेमाल कर सकते हैं। | When the PDF is already smaller than the chosen size. […] = the size. |
| 232 | Making your PDF smaller… | आपकी PDF छोटी की जा रही है… | Progress screen title |
| 233 | Trying a stronger way (try [number]) | और छोटा करने का दूसरा तरीका (कोशिश [number]) | Progress screen, when the first way wasn't enough. [number] = which try (2). |
| 234 | Before: [… 1] → After: [… 2] | पहले: [… 1] → अब: [… 2] | Done screen, after making a PDF smaller. [… 1] = its size before, [… 2] = the new PDF's size. |
| 235 | Text in this PDF may not be selectable after making it this small. | इतना छोटा करने के बाद इस PDF का टेक्स्ट शायद सिलेक्ट नहीं हो पाएगा। | Done screen, when the pages had to become pictures to get this small (PRD F11) |
| 236 | Type a password for the new PDF. It will open only with this password. | नई PDF के लिए पासवर्ड लिखें। यह PDF सिर्फ़ इसी पासवर्ड से खुलेगी। | Lock with password (PRD F15). The title and the big button are "tool_lock". |
| 237 | New password | नया पासवर्ड | The two password boxes |
| 238 | Type the password again | पासवर्ड फिर से लिखें |  |
| 239 | The two passwords are not the same. Please type them again. | दोनों पासवर्ड एक जैसे नहीं हैं। कृपया दोनों फिर से लिखें। | Under the second box when the two passwords are different |
| 240 | If you forget this password, nobody can open this file — not even us. | अगर आप यह पासवर्ड भूल गए, तो कोई भी यह फ़ाइल नहीं खोल पाएगा — हम भी नहीं। | The warning (PRD F15), and a tip under it |
| 241 | Write it down and keep it somewhere safe. | इसे कहीं लिखकर सुरक्षित रखें। |  |
| 242 | Locking your PDF… | आपकी PDF लॉक की जा रही है… | Progress screen title |
| 243 | Type this PDF’s password. The new PDF will open without a password. | इस PDF का पासवर्ड लिखें। नई PDF बिना पासवर्ड के खुलेगी। | Remove password (PRD F15). The title and the big button are "tool_unlock"; the box is "password". |
| 244 | Removing the password… | पासवर्ड हटाया जा रहा है… | Progress screen title |
| 245 | The page becomes a photo. | यह पेज फ़ोटो बनेगा। | A PDF with one page |
| 246 | (1) [number] page becomes a photo.<br>(2+) All [number] pages become photos. Or tap only the pages you want. | (1) [number] पेज फ़ोटो बनेगा।<br>(2+) सभी [number] पेज फ़ोटो बनेंगे। या सिर्फ़ वे पेज टैप करें जो आपको चाहिए। | When no page is tapped: every page becomes a photo. [number] = how many pages (2 or more). |
| 247 | (1) [number] page chosen. Only this page becomes a photo.<br>(2+) [number] pages chosen. Only these pages become photos. | (1) [number] पेज चुना गया। सिर्फ़ यही पेज फ़ोटो बनेगा।<br>(2+) [number] पेज चुने गए। सिर्फ़ यही पेज फ़ोटो बनेंगे। | When some pages are tapped. [number] = how many. |
| 248 | Use all pages | सभी पेज लें | Button next to that: no page chosen any more, every page becomes a photo |
| 249 | (1) Make [number] photo<br>(2+) Make [number] photos | (1) [number] फ़ोटो बनाएँ<br>(2+) [number] फ़ोटो बनाएँ | The big button. [number] = how many photos it makes. |
| 250 | Making photos… | फ़ोटो बन रही हैं… | Progress screen title |
| 251 | Photo quality | फ़ोटो की क्वालिटी | Options: the photo quality (PRD F16), each with a line under it that says what it is good for |
| 252 | Normal | सामान्य |  |
| 253 | Good for WhatsApp. Smaller files. | WhatsApp के लिए अच्छी। फ़ाइलें छोटी। |  |
| 254 | High | ऊँची |  |
| 255 | Sharper, for printing or zooming in. Bigger files. | ज़्यादा साफ़, प्रिंट करने या ज़ूम करने के लिए। फ़ाइलें बड़ी। |  |
| 256 | (1) Your [number] photo is saved<br>(2+) Your [number] photos are saved | (1) आपकी [number] फ़ोटो सेव हो गई<br>(2+) आपकी [number] फ़ोटो सेव हो गईं | After the photos are saved. [number] = how many. |
| 257 | Saved in Pictures › PDF Banao › […] | Pictures › PDF Banao › […] फ़ोल्डर में सेव हुईं | Where they are. […] = the folder's name, like "Bills". "Pictures" and "PDF Banao" are the phone's real folder names. |
| 258 | You can also see them in your Gallery. | आप इन्हें अपनी गैलरी में भी देख सकते हैं। |  |
| 259 | Saved in Pictures › PDF Banao › […] | Pictures › PDF Banao › […] फ़ोल्डर में सेव हुई | The same two lines for one photo (Hindi needs other verb forms) |
| 260 | You can also see it in your Gallery. | आप इसे अपनी गैलरी में भी देख सकते हैं। |  |
| 261 | Share photos | फ़ोटो शेयर करें | Title of Android's share menu for the photos |
| 262 | Photo of page [number] | पेज [number] की फ़ोटो | For TalkBack: a saved photo; a tap shows it big. [number] = its page number. |
| 263 | Where your files are saved | आपकी फ़ाइलें कहाँ सेव होती हैं | Settings (task 5.5): heading |
| 264 | PDFs: Documents › PDF Banao | PDF: Documents › PDF Banao | Folder names stay in English: they are real folder names |
| 265 | Photos made from PDFs: Pictures › PDF Banao | PDF से बनी फ़ोटो: Pictures › PDF Banao |  |
| 266 | They stay on your phone. You can also find them in your phone’s Files app. | ये आपके फ़ोन में ही रहती हैं। आप इन्हें फ़ोन के Files ऐप में भी देख सकते हैं। |  |
| 267 | Open the folder | फ़ोल्डर खोलें | Opens the phone's Files app at Documents › PDF Banao |
| 268 | About PDF Banao | PDF बनाओ के बारे में | Settings: heading |
| 269 | Version […] | वर्ज़न […] | […] = the app's version, like 1.0.2 |
| 270 | Free, with no ads. Works without the internet. Your files stay on your phone. | मुफ़्त, कोई विज्ञापन नहीं। बिना इंटरनेट के चलता है। आपकी फ़ाइलें आपके फ़ोन में ही रहती हैं। |  |
| 271 | Send feedback | सुझाव भेजें | Opens the email app with a new email to the app's maker |
| 272 | PDF Banao feedback | PDF बनाओ के लिए सुझाव | The new email's subject |
| 273 | Open-source licenses | ओपन-सोर्स लाइसेंस | Settings, and the title of that screen |
| 274 | PDF Banao is made with these free libraries. Tap one to read its license. | PDF बनाओ इन मुफ़्त लाइब्रेरी से बना है। किसी पर टैप करके उसका लाइसेंस पढ़ें। |  |
| 275 | Version […1] · […2] | वर्ज़न […1] · […2] | Under a library's name. […1] = its version, […2] = its license's name |
| 276 | Read it at […] | इसे […] पर पढ़ें | When the license's text isn't in the app. […] = a web address |
| 277 | Putting your photos in order… | आपकी फ़ोटो क्रम से लगाई जा रही हैं… | Shown for a moment on phones with Android's older file picker, while the picked photos are put in the order they were taken (added 27 Nov 2026) |
| 278 | See PDF | PDF देखें | Done screen button: opens the PDF in the app's viewer. It was "Open" / "खोलें" (added 27 Nov 2026) |
| 279 | First page of your PDF | आपकी PDF का पहला पेज | TalkBack only: the small picture of the first page at the top of the Done screen (added 27 Nov 2026) |
| 280 | Remove pages | पेज हटाएँ | Home tool and its screen title (task 5b.4) (added 27 Nov 2026) |
| 281 | Tap the pages you want to remove. A new PDF is saved without them. | जो पेज हटाने हैं, उन पर टैप करें। उनके बिना एक नई PDF सेव होगी। | Remove pages: help text above the pages (added 27 Nov 2026) |
| 282 | A PDF needs at least one page. Tap a page again to keep it. | PDF में कम से कम एक पेज होना चाहिए। जो पेज रखना है, उस पर फिर से टैप करें। | Remove pages: shown when every page is tapped (added 27 Nov 2026) |
| 283 | Save new PDF | नई PDF सेव करें | Remove pages: the big button before a page is tapped (greyed) (added 27 Nov 2026) |
| 284 | (1) Save PDF without %d page<br>(2+) Save PDF without %d pages | (1) %d पेज हटाकर PDF सेव करें<br>(2+) %d पेज हटाकर PDF सेव करें | Remove pages: the big button. %d = pages removed (added 27 Nov 2026) |
| 285 | Removing pages… | पेज हटाए जा रहे हैं… | Progress screen title (added 27 Nov 2026) |
| 286 | Will be removed | हट जाएगा | TalkBack only, after "Page 3": a tapped page in Remove pages (added 27 Nov 2026) |
| 287 | Will be kept | रहेगा | TalkBack only, after "Page 3": a page not tapped in Remove pages (added 27 Nov 2026) |
| 288 | Tools for this PDF | इस PDF के लिए टूल | PDF viewer: title of the list the Tools button opens (added 27 Nov 2026) |
| 289 | Make photo smaller | फ़ोटो छोटी करें | Home tool and its screen title (task 5b.6) (added 2 Dec 2026) |
| 290 | Make it under […] | […] से कम करें | Make photo smaller: The big button. […] = a size, like "50 kB" (added 2 Dec 2026) |
| 291 | Making your photo smaller… | आपकी फ़ोटो छोटी की जा रही है… | Make photo smaller: Progress screen title (added 2 Dec 2026) |
| 292 | Whole photo | पूरी फ़ोटो | Make photo smaller: Crop screen: puts the frame around the whole photo (added 2 Dec 2026) |
| 293 | Your photo, as it will be made | आपकी फ़ोटो, जैसी बनेगी | Make photo smaller: For TalkBack: the photo on the screen (added 2 Dec 2026) |
| 294 | Now: […] | अभी: […] | Make photo smaller: Under the photo: how big it is now. […] = a size, like "2.6 MB" (added 2 Dec 2026) |
| 295 | Other photo | दूसरी फ़ोटो | Make photo smaller: Opens the photo picker again (added 2 Dec 2026) |
| 296 | Make it under | इससे कम करें | Make photo smaller: Heading above the sizes ("Under 50 kB" …) (added 2 Dec 2026) |
| 297 | Make the paper white | कागज़ सफ़ेद करें | Make photo smaller: Options: a switch (added 2 Dec 2026) |
| 298 | For a signature on paper: the paper becomes white and the ink dark. | कागज़ पर किए हस्ताक्षर के लिए: कागज़ सफ़ेद और स्याही गहरी हो जाती है। | Make photo smaller (added 2 Dec 2026) |
| 299 | Signature: the paper is made white. | हस्ताक्षर: कागज़ सफ़ेद किया जाएगा। | Make photo smaller: On the screen while that switch is on (added 2 Dec 2026) |
| 300 | Exact size | सही साइज़ | Make photo smaller: Options: a switch (added 2 Dec 2026) |
| 301 | When a form asks for a size, like 200 × 230 pixels or 3.5 × 4.5 cm. | जब फ़ॉर्म कोई साइज़ माँगे, जैसे 200 × 230 पिक्सेल या 3.5 × 4.5 cm। | Make photo smaller (added 2 Dec 2026) |
| 302 | Exact size: [number 1] × [number 2] pixels | सही साइज़: [number 1] × [number 2] पिक्सेल | Make photo smaller: On the screen while it is on. [number 1] = width, [number 2] = height (added 2 Dec 2026) |
| 303 | Type the width and the height in Options, for example 200 and 230. | विकल्प में चौड़ाई और ऊँचाई लिखें, जैसे 200 और 230। | Make photo smaller: When Exact size is on but a side is missing (added 2 Dec 2026) |
| 304 | Width | चौड़ाई | Make photo smaller: Exact size boxes (added 2 Dec 2026) |
| 305 | Height | ऊँचाई | Make photo smaller (added 2 Dec 2026) |
| 306 | Pixels | पिक्सेल | Make photo smaller: The unit of the exact size (added 2 Dec 2026) |
| 307 | cm | cm | Make photo smaller (added 2 Dec 2026) |
| 308 | […] · [number 2] × [number 3] pixels | […] · [number 2] × [number 3] पिक्सेल | Make photo smaller: Photos saved screen, for a photo made smaller. […] = its size, [number 2] × [number 3] = width × height (added 2 Dec 2026) |
| 309 | Your smaller photo | आपकी छोटी फ़ोटो | Make photo smaller: For TalkBack: the saved photo; a tap shows it big (added 2 Dec 2026) |
| 310 | Sign a PDF | PDF पर हस्ताक्षर करें | Home tool and its screen title (task 5b.7) (added 2 Dec 2026) |
| 311 | Tap the page where your signature goes. Drag it to move it. | पेज पर जहाँ हस्ताक्षर चाहिए, वहाँ टैप करें। खिसकाने के लिए उसे खींचें। | Sign a PDF: Sign a PDF (task 5b.7). Help text above the page. (added 2 Dec 2026) |
| 312 | Save signed PDF | हस्ताक्षर वाली PDF सेव करें | Sign a PDF: The big button (added 2 Dec 2026) |
| 313 | Signing your PDF… | आपकी PDF पर हस्ताक्षर हो रहे हैं… | Sign a PDF: Progress screen title (added 2 Dec 2026) |
| 314 | Your signature | आपके हस्ताक्षर | Sign a PDF: For TalkBack: the signature on the page (added 2 Dec 2026) |
| 315 | Previous page | पिछला पेज | Sign a PDF: For TalkBack: the arrows next to "Page 2 of 3" (added 2 Dec 2026) |
| 316 | Next page | अगला पेज | Sign a PDF (added 2 Dec 2026) |
| 317 | Smaller | छोटा करें | Sign a PDF: Make the signature smaller or bigger on the page (added 2 Dec 2026) |
| 318 | Bigger | बड़ा करें | Sign a PDF (added 2 Dec 2026) |
| 319 | Draw again | फिर से बनाएँ | Sign a PDF: Opens the drawing pad for a new signature (added 2 Dec 2026) |
| 320 | Draw your signature | अपने हस्ताक्षर बनाएँ | Sign a PDF: The drawing pad's title (added 2 Dec 2026) |
| 321 | Sign on the line with your finger. It is kept only on this phone. | उँगली से लाइन पर हस्ताक्षर करें। ये सिर्फ़ इसी फ़ोन में रहेंगे। | Sign a PDF (added 2 Dec 2026) |
| 322 | Space to sign | हस्ताक्षर करने की जगह | Sign a PDF: For TalkBack: the white space to draw in (added 2 Dec 2026) |
| 323 | Clear | मिटाएँ | Sign a PDF: Rubs out what was drawn (added 2 Dec 2026) |
| 324 | Use this signature | ये हस्ताक्षर इस्तेमाल करें | Sign a PDF (added 2 Dec 2026) |
| 325 | Write on copies | कॉपी पर लिखें | Home tool and its screen title (task 5b.8) (added 2 Dec 2026) |
| 326 | Write a line across every page, like on a photocopy, so the copy can\'t be used for anything else. | हर पेज पर एक लाइन लिखें, जैसे फ़ोटोकॉपी पर लिखते हैं, ताकि कॉपी किसी और काम में न ली जा सके। | Write on copies: Help text at the top (added 2 Dec 2026) |
| 327 | What to write | क्या लिखना है | Write on copies: The box for the words (added 2 Dec 2026) |
| 328 | For example: For SBI KYC only | जैसे: केवल SBI KYC के लिए | Write on copies: Shown in the empty box (added 2 Dec 2026) |
| 329 | Add today\'s date ([…]) | आज की तारीख जोड़ें ([…]) | Write on copies: A switch. […] = today, like 02-12-2026 (added 2 Dec 2026) |
| 330 | Page 1, as it will be | पेज 1, जैसा बनेगा | Write on copies: For TalkBack: page 1 with the words on it (added 2 Dec 2026) |
| 331 | Write on every page | हर पेज पर लिखें | Write on copies: The big button (added 2 Dec 2026) |
| 332 | Writing on your PDF… | आपकी PDF पर लिखा जा रहा है… | Write on copies: Progress screen title (added 2 Dec 2026) |
| 333 | Add page numbers | पेज नंबर जोड़ें | Home tool, its screen title and its big button (task 5b.9) (added 2 Dec 2026) |
| 334 | Numbers 1, 2, 3… go at the bottom of every page. | हर पेज के नीचे 1, 2, 3… नंबर लगेंगे। | Add page numbers: help text at the top (added 2 Dec 2026) |
| 335 | Page 1, as it will be | पेज 1, जैसा बनेगा | Add page numbers: For TalkBack: page 1 with its number (added 2 Dec 2026) |
| 336 | Where? | कहाँ? | Add page numbers: Heading above the two places (added 2 Dec 2026) |
| 337 | Bottom, in the middle | नीचे, बीच में | Add page numbers (added 2 Dec 2026) |
| 338 | Bottom, on the right | नीचे, दाईं ओर | Add page numbers (added 2 Dec 2026) |
| 339 | Adding page numbers… | पेज नंबर जोड़े जा रहे हैं… | Add page numbers: Progress screen title (added 2 Dec 2026) |
| 340 | Save to My PDFs | मेरी PDF में सेव करें | Viewer: button at the bottom for a PDF opened from WhatsApp or the Files app that isn't in My PDFs (question 14) (added 2 Dec 2026) |
| 341 | Saving to My PDFs… | मेरी PDF में सेव हो रही है… | Viewer: the same button while the copy is saved (added 2 Dec 2026) |
| 342 | Saved to My PDFs | मेरी PDF में सेव हो गई | Viewer: note after the copy is saved (added 2 Dec 2026) |
| 343 | A copy is saved in My PDFs first. | पहले इसकी एक कॉपी मेरी PDF में सेव होगी। | Viewer: under "Tools for this PDF" for such a PDF (added 2 Dec 2026) |
| 344 | To save this PDF, PDF Banao needs permission to store files. Tap Save to My PDFs and choose Allow, or allow it in Settings. | इस PDF को सेव करने के लिए PDF बनाओ को फ़ाइलें रखने की अनुमति चाहिए। मेरी PDF में सेव करें दबाएँ और अनुमति दें चुनें, या सेटिंग में अनुमति दें। | Viewer: Android 8 and 9 only, after "Don't allow" (added 2 Dec 2026) |
