# G52GRP Team 38 - Galaxian

This is the repository of Team 38 of the G52GRP second year group project at the University of Nottingham working on Professor Graham Hutton's project - remaking the Galaxian arcade game.
The team consists of six members; in alphabetical order:
- Sri Mahendran - psysvm
- Mohammed Bait Othman - psymab
- Kamil Skora - psyks8
- Louis Tsang - psylt2
- Shuchi Zhang - scysz2
- Xuanhao Zhang - scyxz1

## Getting Started

Follow these instructions to get the game running on your machine.

### Prerequisites

- Java SDK 10 or higher. [10 can be found here](https://www.oracle.com/java/technologies/java-archive-javase10-downloads.html).
- An IDE for Java ([Eclipse](https://www.eclipse.org/)/[IntelliJ](https://www.jetbrains.com/idea/) preferred)
- [LWJGL 2.9.3](http://legacy.lwjgl.org/download.php.html) (for Mac users)

Follow instructions given by installers of the above software, then proceed.

### Eclipse Startup Guide

Follow these instructions if you decide to use the Eclipse IDE to get the project running.

1. Clone the project
2. In Eclipse navigate to the top left then:
    - Click File > Open Projects From File System
    - Click Directory in the dialog box
    - Navigate to the directory where you cloned the project
    - Select team38_project
    - Ensure only the team38_project box is ticked
3. Right click the project in the Package Explorer
4. Go to Build Path > Configure Build Path
    - Go to the Source tab, and remove the team38_project/src folder
    - Once done, add that same folder again using Add Folder and clicking on the src folder
    - Add the resources folder as a folder too
    - After this, click Apply and Close, the src folder should be organised properly now
    - Return to the Configure Build Path screen and go to the Libraries tab
    - Click Add Library > User Library > User Libraries > New
    - Name the library Slick2D/Slick > Ok
    - Select the library and click Add JARs
        - Navigate to slick2D/lib
        - Select the JARs lwjgl, lwjgl_util, slick.jar, jinput.jar, jogg-0.0.7, and jorbis-0.0.15
        - Click ok
    - Tick the Slick2D box and hit Finish
    - Ensure the library is in the Classpath
    - Click the library dropdown
        - Click Native library location > Edit > Workspace
        - Select slick2D > Ok
5. The project should now run from the Main.java class

### IntelliJ Startup Guide

Follow these instructions if you decide to use the IntelliJ IDE to get the project running.

1. Clone the project
2. Import the project as existing projects and use JDK 11
3. In Intellij navigate to the top right then:
    - Click Project Structure
    - Click Modules on the left
    - Set resources folder to resources
    - Click OK to save the change
4. Click Libraries on the left of Project Structure
    - Add native library locations for lwjgl 2.9.3
        - Navigate to lwjgl-2.9.3/native/windows(mac)
        - Select the entire folder
        - Click add and save the change
	- Other libraries are added automatically when importing
4. Edit run configuration
    - Click Edit Run Configuration on the top
	- CHoose galaxian.main.Main as the main class
    - Click OK to save the change
5. The project should now run from the Main.java class