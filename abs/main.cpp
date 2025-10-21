#include <iostream>
#include <unistd.h>
using namespace std;

class bikeAssit{
    private:
        /*
            assist status: indicator whether the pedal has triggered the switch to start assisting the bike
            - true = assisting
            - false = not assisting
        */
        bool assistStatus, deviceOn = false;
        /*
            deviceOn: indicator for if the device is powered on 
            - used for led indicators 
        */
        const int maxAssistingSpeed = 25;
        /* 
            - const max assisting speed
            - max speed the motor will assist the user
        */
        int maxUserSpeed, absUsesInOneRun, currentSpeed, batterylife = 0;
        /*
            variables used for tracking:
            - maxUserSpeed: the maximum speed the user has reached in one ride
            - absUsesInOneRun: the number of times the abs has been used in one ride
            - currentSpeed: the current speed of the bike
            - batterylife: the current battery life percentage
        */
    public:
    bikeAssit(){
        deviceOn = true;
        // write command to turn on led indicator
    }
    bool getAssistStatus(){
        return assistStatus;
    }
    // implement a sensor indicator to read pedal status
    // one for start and one for braking
    void setStartAssist(bool start){
        assistStatus = start;
        /*
            if pedal_sensor is triggered:
                assistStatus = true
            else if brake_sensor is triggered:
                assistStatus = false
            else:
                return
        */
    }
    int getMaxUserSpeed(){
        return maxUserSpeed;
    }
    void setMaxUserSpeed(int maxSpeed){
        maxUserSpeed = maxSpeed;
    }
    void startAssist(){
        if (getAssistStatus() == true){
            for (int i = currentSpeed; i <= maxAssistingSpeed; i++){
                // increment assistance gradually
                sleep(100); // wait 100 milliseconds
                cout << "assisting at speed: " << i << endl;
                if (getMaxUserSpeed() < currentSpeed){
                    setMaxUserSpeed(currentSpeed);
                }
                // implement a break for if stop is triggered
                if (!getAssistStatus()){
                    stopping();
                    break;
                }
            }
        }
    }
    void stopping(){
        // stop the device
        // implement abs system ideas
        /*
            if brake clutch is pressed hard enough and current speed is above a certain number, stutter the brake
            else, immediately cut assistance
        */
    }
    protected:
};

int main(){
    cout << "hello world" << endl;
    return 0;
}




/*

needed components: 
- start 
    - start assist
        - when the pedal is read to start, begin pedal assistance
            - increment assistance gradually
    - stop assist
        - if break is pressed, stop assistance
            - immediately cut assistance
    - breaking
        - if break is pressed hardly, stutter the break

- look into communication with c++ and react native
- what data needs to be recorded and stored

ideas:
- left right indicator
- breaking indicator 
- 
*/