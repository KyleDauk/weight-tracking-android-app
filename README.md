# Weight Tracking Android Application

### Project Overview
This repository contains the completed code and launch plan for a targeted, user-centric Android Weight Tracking application. 

**Briefly summarize the requirements and goals of the app you developed. What user needs was this app designed to address?**
The application was designed as a highly focused utility to allow users to log their weight, view historical trends, and receive a notification when a target goal is reached. It specifically addresses the needs of goal-driven users, those focused on body recomposition, and clinically motivated individuals by stripping away the feature bloat and intrusive data requests commonly found in generic fitness apps.

**What screens and features were necessary to support user needs and produce a user-centered UI for the app? How did your UI designs keep users in mind? Why were your designs successful?**
Core features include a fast-entry Weight Grid, a Goal Weight tracker, and a Measurements/BMI calculator for recomposition users. The UI was designed around a clean, distraction-free interface matching the app's teal brand color. The design kept users in mind by minimizing the number of clicks required to log an entry and strictly limiting permissions to protect user privacy. These designs were successful because they prioritized a frictionless, trustworthy workflow.

**How did you approach the process of coding your app? What techniques or strategies did you use? How could those techniques or strategies be applied in the future?**
The application was developed using Java for Android, leveraging SQLite for local data persistence and applying lifecycle-aware coding practices to maintain stability. I structured the application to cleanly separate UI components from the underlying business logic. As I pursue remote software engineering roles, I will continue applying these Agile strategies to build modular, secure, and maintainable enterprise software.

**How did you test to ensure your code was functional? Why is this process important, and what did it reveal?**
I functionally tested the application using the Android Studio emulator, verifying the builds against `minSdkVersion 24` and `targetSdkVersion 34`. This process revealed how the app handled database inputs and triggered notification logic. Rigorous testing is critical because it highlights the difference between code that compiles and code that behaves predictably in a production runtime environment.

**Consider the full app design and development process from initial planning to finalization. Where did you have to innovate to overcome a challenge?**
A significant challenge was aligning the required SMS alert feature with Google Play's strict permission policies regarding the `SEND_SMS` permission group. To overcome this production blocker, I innovated a launch plan that pivots the store-ready architecture toward using `NotificationCompat` for local device notifications, ensuring the app remains compliant and publishable without sacrificing the core user experience.

**In what specific component of your mobile app were you particularly successful in demonstrating your knowledge, skills, and experience?**
I was particularly successful in architecting the local SQLite database via `DatabaseHelper.java` and integrating it seamlessly with the `WeightGridActivity`[cite: 3, 4]. This demonstrated my ability to handle persistent local storage securely and dynamically update a responsive user interface based on data state changes.
