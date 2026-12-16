# MediTrack — Healthcare Management Capstone

MediTrack is an educational Java desktop application that demonstrates common healthcare-management workflows with fictional sample data.

## Features

- Role-based demo accounts for doctor, patient, and administrator
- Patient records and search
- Appointment scheduling and status tracking
- Medication tracking
- Vitals, lab results, and diagnosis records
- Password hashing and optional authenticator-based MFA
- AES-GCM encrypted local data storage
- Session inactivity timeout and audit log
- Optional SQLite export for demonstration data

## Preview

![MediTrack dashboard](MediTrack_Running_Dashboard.png)

## Requirements

- Java 17 or newer
- Windows, macOS, or Linux

## Run the application

1. Download `MediTrack_Runnable.jar` from this repository.
2. Open a terminal or command prompt in the folder where you downloaded it.
3. Run:

   ```bash
   java -jar MediTrack_Runnable.jar
   ```

   You may also be able to double-click the JAR file if Java is installed and associated with `.jar` files.

On first launch, MediTrack asks you to create a local storage passphrase of at least 12 characters. Create your own passphrase and do not share it.

## Demo accounts

These accounts contain fictional demonstration data:

| Role | Email | Password |
|---|---|---|
| Doctor | `doctor@meditrack.demo` | `DemoDoctor2026!` |
| Patient | `patient@meditrack.demo` | `DemoPatient2026!` |
| Admin | `admin@meditrack.demo` | `DemoAdmin2026!` |

These are shared demo credentials and are visible to anyone who downloads the project. They are not private accounts. Do not use them for real or sensitive information.

## Source code

The main source file is `MediTrackCapstone.java`. To compile it with a Java 17+ JDK:

```bash
javac MediTrackCapstone.java
java MediTrackCapstone
```

The application uses local encrypted file storage by default. The optional SQLite export requires a SQLite JDBC driver to be added separately to the classpath.

## Important privacy and safety notice

**Educational prototype only.** MediTrack is not production healthcare software, is not certified as HIPAA-compliant, and must not be used for clinical decisions or real patient information. Use fictional data only.

The local data file is encrypted, but this project has not undergone an independent security or privacy audit. Do not interpret the included security features as a guarantee of production-grade security.

## Project information

Computer Science Capstone Project  
Chicago State University
