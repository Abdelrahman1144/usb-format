# Changelog / سجل التغييرات

كل نسخة بالعربي والإنجليزي، الأحدث أولاً. / Every version in Arabic and English, newest first.

## 1.1 (versionCode 2)

- شاشة مسح آمن بخمس طرق: NIST 800-88 (تمريرة أصفار)، ISM-6 (تمريرتين عشوائي)، DoD 5220.22-M (3 تمريرات)، Schneier (7 تمريرات)، Gutmann (35 تمريرة)، مع تحقق بالقراءة (بدون / عينة / كامل)، شريط تقدم وإلغاء.
- شاشة اختبار سرعة: متسلسل / عشوائي / الاتنين، وقراءة فقط أو قراءة وكتابة. وضع القراءة والكتابة بيقرا البلوك وبيكتب نفس البايتات في نفس المكان، فمحتوى الفلاشة بيفضل زي ما هو.
- شاشة مساعدة بتشرح كل خيار وكل طريقة مسح، وشاشة توصيل OTG بخطوات حسب الشركة (منها مسار OPPO) وزرار يفتح إعدادات USB.
- قائمة (⋮) فيها: توصيل OTG، مساعدة، عن التطبيق.
- Secure wipe screen with five methods: NIST 800-88 (single zero pass), ISM-6 (two random passes), DoD 5220.22-M (3 passes), Schneier (7 passes), Gutmann (35 passes), with read-back verification (none / sampled / full), a progress bar and cancel.
- Speed test screen: sequential / random / both, read-only or read-write. Read-write mode writes back the exact bytes it just read to the same place, so the drive's contents stay as they were.
- Help screen explaining every option and wipe method, and an OTG connection screen with per-brand steps (including the OPPO path) and a button that opens the USB settings.
- Overflow menu (⋮): OTG connection, help, about.

## 1.0 (versionCode 1)

- أول نسخة: كشف الفلاشة عبر OTG، قراءة السعة وحجم القطاع، وتهيئة FAT16 / FAT32 / exFAT على مستوى القطاعات عبر أوامر SCSI، بجدول MBR أو GPT، وحجم كلاستر تلقائي أو يدوي، واسم فوليوم، مع تأكيد قبل التنفيذ وشريط تقدم وإلغاء.
- First version: USB detection over OTG, capacity and sector size read-out, and sector-level FAT16 / FAT32 / exFAT formatting over SCSI commands, with MBR or GPT, automatic or manual cluster size, a volume label, plus a confirmation step, a progress bar and cancel.
