import javax.swing.*;
import javax.swing.border.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.io.*;
import java.nio.file.*;
import java.security.*;
import java.security.spec.*;
import java.time.*;
import java.time.format.*;
import java.util.*;
import javax.crypto.*;
import javax.crypto.spec.*;
import java.sql.*;
import javax.swing.event.*;

/** MediTrack Capstone - Java 17+ single-file educational healthcare application.
 * Uses encrypted local storage (NOT a SQL database). Use fictional patient data only.
 */
public class MediTrackCapstone {
    static final Color NAVY=new Color(17,29,48), DARK=new Color(24,27,34), BLUE=new Color(29,105,184), BG=new Color(240,244,249);
    static final Path FILE=Paths.get("meditrack-secure.dat");
    static final SecureRandom RANDOM=new SecureRandom();
    static final DateTimeFormatter DATE=DateTimeFormatter.ofPattern("yyyy-MM-dd");
    JFrame frame; JPanel main=new JPanel(new BorderLayout()); Data data; User signedIn; char[] masterKey;
    int failures=0; long lockedUntil=0, lastActivity=System.currentTimeMillis();
    javax.swing.Timer inactivity;

    static class User implements Serializable {
        private static final long serialVersionUID=1L;
        String email, name, role, hash; boolean active=true; String totpSecret, recoveryHash;
        User(String e,String n,String r,String h){email=e;name=n;role=r;hash=h;}
    }
    static class Patient implements Serializable {
        private static final long serialVersionUID=1L;
        int id; String name,dob,phone,allergies,history;
        Patient(int i,String n,String d,String p,String a,String h){id=i;name=n;dob=d;phone=p;allergies=a;history=h;}
    }
    static class Appointment implements Serializable {
        private static final long serialVersionUID=1L;
        int patientId; String date,doctor,reason,status;
        Appointment(int i,String d,String doc,String r){patientId=i;date=d;doctor=doc;reason=r;status="Scheduled";}
    }
    static class Medication implements Serializable {
        private static final long serialVersionUID=1L;
        int patientId; String name,dose,instructions;
        Medication(int i,String n,String d,String in){patientId=i;name=n;dose=d;instructions=in;}
    }
    static class Event implements Serializable {
        private static final long serialVersionUID=1L;
        String when,actor,action;
        Event(String w,String a,String x){when=w;actor=a;action=x;}
    }
    static class Vital implements Serializable {private static final long serialVersionUID=1L; int patientId; String date,bloodPressure,heartRate,temperature,oxygen; Vital(int id,String bp,String hr,String t,String o){patientId=id;date=LocalDate.now().toString();bloodPressure=bp;heartRate=hr;temperature=t;oxygen=o;}}
    static class Lab implements Serializable {private static final long serialVersionUID=1L; int patientId;String date,test,result,reference;Lab(int id,String t,String r,String ref){patientId=id;date=LocalDate.now().toString();test=t;result=r;reference=ref;}}
    static class Diagnosis implements Serializable {private static final long serialVersionUID=1L;int patientId;String date,name,code;Diagnosis(int id,String n,String c){patientId=id;date=LocalDate.now().toString();name=n;code=c;}}
    static class Data implements Serializable {
        private static final long serialVersionUID=1L;
        java.util.List<User> users=new ArrayList<>();
        java.util.List<Patient> patients=new ArrayList<>();
        java.util.List<Appointment> appointments=new ArrayList<>();
        java.util.List<Medication> medications=new ArrayList<>();
        java.util.List<Event> events=new ArrayList<>();
        java.util.List<Vital> vitals=new ArrayList<>(); java.util.List<Lab> labs=new ArrayList<>(); java.util.List<Diagnosis> diagnoses=new ArrayList<>();
        int nextId=1001;
    }
    public static void main(String[] args){SwingUtilities.invokeLater(()->new MediTrackCapstone().start());}
    void start(){
        try {UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());}catch(Exception ignored){}
        frame=new JFrame("MediTrack | Healthcare Management Capstone");
        frame.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        frame.addWindowListener(new java.awt.event.WindowAdapter(){public void windowClosing(java.awt.event.WindowEvent e){close();}});
        frame.setSize(1150,750);frame.setMinimumSize(new Dimension(900,600));frame.setLocationRelativeTo(null);
        if(!unlock()){frame.dispose();return;}
        frame.setContentPane(main);showLogin();frame.setVisible(true);
        inactivity=new javax.swing.Timer(30000,e->{if(signedIn!=null&&System.currentTimeMillis()-lastActivity>15*60*1000L){audit("Session expired");signedIn=null;showLogin();alert("Session expired after 15 minutes of inactivity.");}});
        inactivity.start();
        Toolkit.getDefaultToolkit().addAWTEventListener(e->{if(e instanceof java.awt.event.KeyEvent||e instanceof java.awt.event.MouseEvent)lastActivity=System.currentTimeMillis();},AWTEvent.KEY_EVENT_MASK|AWTEvent.MOUSE_EVENT_MASK);
    }
    boolean unlock(){
        boolean existing=Files.exists(FILE);
        for(int attempt=0;attempt<3;attempt++){
            JPasswordField field=new JPasswordField(25);
            JPanel panel=new JPanel(new BorderLayout(0,10));
            panel.add(new JLabel(existing?"Enter your MediTrack storage passphrase:":"Create a storage passphrase (at least 12 characters):"),BorderLayout.NORTH);
            panel.add(field,BorderLayout.CENTER);
            int result=JOptionPane.showConfirmDialog(frame,panel,"MediTrack Encrypted Storage",JOptionPane.OK_CANCEL_OPTION,JOptionPane.PLAIN_MESSAGE);
            if(result!=JOptionPane.OK_OPTION)return false;
            char[] entered=field.getPassword();
            if(entered.length<12){Arrays.fill(entered,'\0');alert("Passphrase must contain at least 12 characters.");continue;}
            try{
                masterKey=entered;
                if(existing)load();
                else{data=new Data();seed();save();}
                return true;
            }catch(Exception ex){Arrays.fill(entered,'\0');masterKey=null;alert("Unable to unlock data. Check the passphrase or file. Existing data was not overwritten.");}
        }
        return false;
    }
    static SecretKey derive(char[] pass,byte[] salt)throws Exception{
        PBEKeySpec spec=new PBEKeySpec(pass,salt,210000,256);
        try{return new SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded(),"AES");}
        finally{spec.clearPassword();}
    }
    void save(){
        if(masterKey==null||data==null)return;
        try{
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();
            try(ObjectOutputStream out=new ObjectOutputStream(bytes)){out.writeObject(data);}
            byte[] salt=new byte[16],iv=new byte[12];RANDOM.nextBytes(salt);RANDOM.nextBytes(iv);
            Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.ENCRYPT_MODE,derive(masterKey,salt),new GCMParameterSpec(128,iv));
            byte[] ciphertext=cipher.doFinal(bytes.toByteArray());
            Path tmp=Paths.get(FILE.toString()+".tmp");
            try(DataOutputStream out=new DataOutputStream(Files.newOutputStream(tmp))){out.writeInt(0x4D545231);out.write(salt);out.write(iv);out.writeInt(ciphertext.length);out.write(ciphertext);}
            try{Files.move(tmp,FILE,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}catch(AtomicMoveNotSupportedException ex){Files.move(tmp,FILE,StandardCopyOption.REPLACE_EXISTING);}
        }catch(Exception ex){alert("Unable to save encrypted data: "+ex.getMessage());}
    }
    void load()throws Exception{
        byte[] salt=new byte[16],iv=new byte[12],ciphertext;
        try(DataInputStream in=new DataInputStream(Files.newInputStream(FILE))){
            if(in.readInt()!=0x4D545231)throw new IOException("Unknown file format");
            in.readFully(salt);in.readFully(iv);int length=in.readInt();
            if(length<16||length>20_000_000)throw new IOException("Invalid file size");
            ciphertext=new byte[length];in.readFully(ciphertext);
        }
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.DECRYPT_MODE,derive(masterKey,salt),new GCMParameterSpec(128,iv));
        byte[] plain=cipher.doFinal(ciphertext);
        try(ObjectInputStream in=new ObjectInputStream(new ByteArrayInputStream(plain))){
            in.setObjectInputFilter(info->{
                if(info.depth()>30||info.references()>100000||info.arrayLength()>100000)return ObjectInputFilter.Status.REJECTED;
                Class<?> c=info.serialClass();if(c==null)return ObjectInputFilter.Status.UNDECIDED;
                while(c.isArray())c=c.getComponentType();
                if(c.isPrimitive()||c.getName().startsWith("java.lang.")||c.getName().startsWith("java.util.")||c.getName().startsWith("MediTrackCapstone$"))return ObjectInputFilter.Status.ALLOWED;
                return ObjectInputFilter.Status.REJECTED;
            });
            data=(Data)in.readObject(); if(data.vitals==null)data.vitals=new ArrayList<>();if(data.labs==null)data.labs=new ArrayList<>();if(data.diagnoses==null)data.diagnoses=new ArrayList<>();
        }finally{Arrays.fill(plain,(byte)0);}
    }
    static String passwordHash(char[] pw){
        try{byte[] salt=new byte[16];RANDOM.nextBytes(salt);PBEKeySpec spec=new PBEKeySpec(pw,salt,210000,256);
            byte[] hash;try{hash=SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();}finally{spec.clearPassword();}
            return Base64.getEncoder().encodeToString(salt)+":"+Base64.getEncoder().encodeToString(hash);
        }catch(Exception e){throw new IllegalStateException(e);}
    }
    static boolean checkPassword(char[] pw,String stored){
        try{String[] parts=stored.split(":");byte[] salt=Base64.getDecoder().decode(parts[0]);byte[] expected=Base64.getDecoder().decode(parts[1]);
            PBEKeySpec spec=new PBEKeySpec(pw,salt,210000,expected.length*8);
            try{return MessageDigest.isEqual(expected,SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded());}finally{spec.clearPassword();}
        }catch(Exception e){return false;}
    }
    void seed(){
        data.users.add(new User("doctor@meditrack.demo","Dr. Taylor","DOCTOR",passwordHash("DemoDoctor2026!".toCharArray())));
        data.users.add(new User("admin@meditrack.demo","System Admin","ADMIN",passwordHash("DemoAdmin2026!".toCharArray())));
        data.users.add(new User("patient@meditrack.demo","Alex Morgan","PATIENT",passwordHash("DemoPatient2026!".toCharArray())));
        data.patients.add(new Patient(data.nextId++,"Alex Morgan","2001-04-14","555-0101","None known","Annual wellness check"));
        data.patients.add(new Patient(data.nextId++,"Jordan Lee","1995-08-22","555-0102","Penicillin","Asthma"));
        data.appointments.add(new Appointment(1001,LocalDate.now().plusDays(3).toString(),"Dr. Taylor","Annual checkup"));
        data.medications.add(new Medication(1002,"Albuterol","As prescribed","Demonstration record only"));
    }
    void audit(String action){data.events.add(new Event(LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")),signedIn==null?"System":signedIn.email,action));save();}
    void close(){save();if(masterKey!=null)Arrays.fill(masterKey,'\0');frame.dispose();System.exit(0);}
    void alert(String s){JOptionPane.showMessageDialog(frame,s,"MediTrack",JOptionPane.INFORMATION_MESSAGE);}
    JPanel page(){JPanel p=new JPanel(new BorderLayout(12,12));p.setBackground(BG);p.setBorder(new EmptyBorder(18,18,18,18));return p;}
    JLabel heading(String s){JLabel l=new JLabel(s);l.setFont(new Font("SansSerif",Font.BOLD,24));l.setForeground(NAVY);return l;}
    JButton button(String s){JButton b=new JButton(s);b.setOpaque(true);b.setContentAreaFilled(true);b.setBorder(new CompoundBorder(new LineBorder(new Color(12,35,65),1),new EmptyBorder(10,18,10,18)));b.setFont(new Font("SansSerif",Font.BOLD,13));b.setBackground(BLUE);b.setForeground(Color.WHITE);b.setFocusPainted(false);b.setOpaque(true);return b;}
    JPanel fields(String[] labels,JComponent[] components){JPanel p=new JPanel(new GridLayout(labels.length,2,12,12));p.setBorder(new EmptyBorder(12,12,12,12));for(int i=0;i<labels.length;i++){p.add(new JLabel(labels[i]));p.add(components[i]);}return p;}
    String prompt(String label){return JOptionPane.showInputDialog(frame,label);}
    DefaultTableModel model(String... columns){return new DefaultTableModel(columns,0){public boolean isCellEditable(int r,int c){return false;}};}
    JTable table(DefaultTableModel m){JTable t=new JTable(m);t.setRowHeight(30);t.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);t.getTableHeader().setBackground(DARK);t.getTableHeader().setForeground(Color.WHITE);t.getTableHeader().setFont(new Font("SansSerif",Font.BOLD,13));return t;}
    JTabbedPane tabs(){JTabbedPane t=new JTabbedPane();t.setFont(new Font("SansSerif",Font.BOLD,14));t.setBackground(DARK);t.setForeground(Color.WHITE);t.setOpaque(true);t.setUI(new javax.swing.plaf.basic.BasicTabbedPaneUI(){
        protected void paintTabBackground(Graphics g,int placement,int index,int x,int y,int w,int h,boolean selected){g.setColor(selected?BLUE:DARK);g.fillRect(x,y,w,h);}
        protected void paintText(Graphics g,int placement,Font font,java.awt.FontMetrics metrics,int index,String title,Rectangle rect,boolean selected){g.setFont(font);g.setColor(Color.WHITE);g.drawString(title,rect.x,rect.y+metrics.getAscent());}
        protected void paintFocusIndicator(Graphics g,int placement,Rectangle[] rects,int index,Rectangle iconRect,Rectangle textRect,boolean selected){}
    });return t;}
    void setScreen(JComponent c){main.removeAll();main.add(c,BorderLayout.CENTER);main.revalidate();main.repaint();lastActivity=System.currentTimeMillis();}
    void showLogin(){
        JPanel outer=new JPanel(new GridBagLayout());outer.setBackground(BG);
        JPanel box=new JPanel();box.setLayout(new BoxLayout(box,BoxLayout.Y_AXIS));box.setBackground(Color.WHITE);box.setBorder(new CompoundBorder(new LineBorder(new Color(200,210,225)),new EmptyBorder(35,45,35,45)));box.setPreferredSize(new Dimension(460,430));
        JLabel logo=heading("+ MediTrack");logo.setAlignmentX(Component.CENTER_ALIGNMENT);box.add(logo);box.add(Box.createVerticalStrut(12));
        JLabel sub=new JLabel("Secure Healthcare Management | Capstone Demo");sub.setAlignmentX(Component.CENTER_ALIGNMENT);box.add(sub);box.add(Box.createVerticalStrut(25));
        JTextField email=new JTextField("doctor@meditrack.demo",25);JPasswordField pw=new JPasswordField(25);
        box.add(new JLabel("Email"));box.add(email);box.add(Box.createVerticalStrut(12));box.add(new JLabel("Password"));box.add(pw);box.add(Box.createVerticalStrut(16));
        JButton sign=button("Sign In");sign.setBackground(NAVY);sign.setForeground(Color.WHITE);sign.setMaximumSize(new Dimension(350,46));sign.setAlignmentX(Component.CENTER_ALIGNMENT);box.add(sign);box.add(Box.createVerticalStrut(20));
        JTextArea info=new JTextArea("Demo accounts (fictional data only):\nDoctor: doctor@meditrack.demo / DemoDoctor2026!\nPatient: patient@meditrack.demo / DemoPatient2026!\nAdmin: admin@meditrack.demo / DemoAdmin2026!");
        info.setEditable(false);info.setBackground(Color.WHITE);info.setFont(new Font("SansSerif",Font.PLAIN,12));box.add(info);
        Runnable login=()->{
            if(System.currentTimeMillis()<lockedUntil){alert("Too many failed attempts. Try again in 60 seconds.");return;}
            char[] password=pw.getPassword();String em=email.getText().trim().toLowerCase(Locale.ROOT);User found=null;
            for(User u:data.users)if(u.active&&u.email.equals(em))found=u;
            boolean valid=found!=null&&checkPassword(password,found.hash);Arrays.fill(password,'\0');pw.setText("");
            if(!valid){failures++;if(failures>=5){lockedUntil=System.currentTimeMillis()+60000;failures=0;}audit("Failed login");alert("Invalid credentials.");return;}
            if(found.totpSecret!=null){String code=prompt("Enter 6-digit authenticator code or your recovery code:");if(code==null||!(verifyTotp(found.totpSecret,code)||recoveryMatches(found,code))){audit("Failed MFA verification");alert("Invalid verification code.");return;}}
            failures=0;signedIn=found;audit("Login");showDashboard();
        };
        sign.addActionListener(e->login.run());pw.addActionListener(e->login.run());outer.add(box);setScreen(outer);
    }
    void showDashboard(){
        JPanel shell=new JPanel(new BorderLayout());JPanel bar=new JPanel(new BorderLayout());bar.setBackground(NAVY);bar.setBorder(new EmptyBorder(12,20,12,20));
        JLabel title=new JLabel("+ MediTrack     |     "+signedIn.name+" ("+signedIn.role+")");title.setForeground(Color.WHITE);title.setFont(new Font("SansSerif",Font.BOLD,19));bar.add(title,BorderLayout.WEST);
        JButton logout=button("Log Out");logout.addActionListener(e->{audit("Logout");signedIn=null;showLogin();});bar.add(logout,BorderLayout.EAST);shell.add(bar,BorderLayout.NORTH);
        JTabbedPane t=tabs();t.addTab("Overview",overview());t.addTab("Patients",patientsPanel());t.addTab("Appointments",appointmentsPanel());t.addTab("Medications",medicationsPanel());
        if(signedIn.role.equals("ADMIN"))t.addTab("Users",usersPanel());
        t.addTab("Medical Records",medicalRecordsPanel());t.addTab("Security",securityPanel());if(signedIn.role.equals("ADMIN"))t.addTab("Database Export",databasePanel());t.addTab("Audit Log",auditPanel());shell.add(t,BorderLayout.CENTER);setScreen(shell);
    }
    Patient ownPatient(){if(!signedIn.role.equals("PATIENT"))return null;for(Patient p:data.patients)if(p.name.equalsIgnoreCase(signedIn.name))return p;return null;}
    boolean visible(Patient p){return !signedIn.role.equals("PATIENT")||(ownPatient()!=null&&ownPatient().id==p.id);}
    Patient getPatient(int id){for(Patient p:data.patients)if(p.id==id)return p;return null;}
    JPanel overview(){JPanel p=page();p.add(heading("Healthcare Overview"),BorderLayout.NORTH);
        JPanel cards=new JPanel(new GridLayout(2,2,18,18));cards.setOpaque(false);
        long visibleCount=data.patients.stream().filter(this::visible).count();
        long appCount=data.appointments.stream().filter(a->{Patient pt=getPatient(a.patientId);return pt!=null&&visible(pt);}).count();
        long medCount=data.medications.stream().filter(m->{Patient pt=getPatient(m.patientId);return pt!=null&&visible(pt);}).count();
        cards.add(statCard("Patients",visibleCount,new Color(26,92,169)));
        cards.add(statCard("Appointments",appCount,new Color(29,130,99)));
        cards.add(statCard("Medications",medCount,new Color(144,85,178)));
        cards.add(statCard("Medical Records",data.vitals.stream().filter(v->{Patient pt=getPatient(v.patientId);return pt!=null&&visible(pt);}).count()+data.labs.stream().filter(v->{Patient pt=getPatient(v.patientId);return pt!=null&&visible(pt);}).count()+data.diagnoses.stream().filter(v->{Patient pt=getPatient(v.patientId);return pt!=null&&visible(pt);}).count(),new Color(191,109,36)));
        p.add(cards,BorderLayout.CENTER);JLabel note=new JLabel("Educational demonstration only - use fictional patient data; not for clinical decisions.");note.setForeground(NAVY);p.add(note,BorderLayout.SOUTH);return p;
    }
    JPanel statCard(String name,long value,Color color){JPanel c=new JPanel(new BorderLayout(10,10));c.setBackground(Color.WHITE);c.setBorder(new CompoundBorder(new MatteBorder(0,6,0,0,color),new EmptyBorder(24,24,24,24)));JLabel number=new JLabel(String.valueOf(value));number.setFont(new Font("SansSerif",Font.BOLD,42));number.setForeground(color);JLabel label=new JLabel(name);label.setFont(new Font("SansSerif",Font.BOLD,17));label.setForeground(NAVY);c.add(label,BorderLayout.NORTH);c.add(number,BorderLayout.CENTER);return c;}
    JPanel patientsPanel(){JPanel p=page();DefaultTableModel m=model("ID","Name","Date of Birth","Phone","Allergies","History");
        for(Patient pt:data.patients)if(visible(pt))m.addRow(new Object[]{pt.id,pt.name,pt.dob,pt.phone,pt.allergies,pt.history});JTable t=table(m);
        JPanel top=new JPanel(new BorderLayout(10,10));top.setOpaque(false);top.add(heading("Patient Records"),BorderLayout.WEST);
        JTextField search=new JTextField();search.setToolTipText("Search name, ID, allergies, or medical history");
        search.setPreferredSize(new Dimension(290,34));top.add(search,BorderLayout.CENTER);
        Runnable refresh=()->{m.setRowCount(0);String q=search.getText().trim().toLowerCase(Locale.ROOT);for(Patient pt:data.patients)if(visible(pt)&&(q.isEmpty()||String.valueOf(pt.id).contains(q)||pt.name.toLowerCase(Locale.ROOT).contains(q)||pt.allergies.toLowerCase(Locale.ROOT).contains(q)||pt.history.toLowerCase(Locale.ROOT).contains(q)))m.addRow(new Object[]{pt.id,pt.name,pt.dob,pt.phone,pt.allergies,pt.history});};
        search.getDocument().addDocumentListener(new DocumentListener(){public void insertUpdate(DocumentEvent e){refresh.run();}public void removeUpdate(DocumentEvent e){refresh.run();}public void changedUpdate(DocumentEvent e){refresh.run();}});
        if(signedIn.role.equals("DOCTOR")){JButton add=button("+ Add Patient");top.add(add,BorderLayout.EAST);add.addActionListener(e->{
            JTextField n=new JTextField(),dob=new JTextField("2000-01-01"),phone=new JTextField(),allergies=new JTextField(),history=new JTextField();
            if(JOptionPane.showConfirmDialog(frame,fields(new String[]{"Full Name","DOB (YYYY-MM-DD)","Phone","Allergies","History"},new JComponent[]{n,dob,phone,allergies,history}),"New Patient",JOptionPane.OK_CANCEL_OPTION)!=JOptionPane.OK_OPTION)return;
            try{if(n.getText().trim().isEmpty())throw new IllegalArgumentException("Name is required");LocalDate.parse(dob.getText().trim(),DATE);
                data.patients.add(new Patient(data.nextId++,n.getText().trim(),dob.getText().trim(),phone.getText().trim(),allergies.getText().trim(),history.getText().trim()));audit("Created patient");showDashboard();
            }catch(Exception ex){alert("Invalid patient information: "+ex.getMessage());}
        });}
        p.add(top,BorderLayout.NORTH);p.add(new JScrollPane(t),BorderLayout.CENTER);return p;
    }
    JPanel appointmentsPanel(){JPanel p=page();DefaultTableModel m=model("Patient ID","Patient","Date","Doctor","Reason","Status");
        for(Appointment a:data.appointments){Patient pt=getPatient(a.patientId);if(pt!=null&&visible(pt))m.addRow(new Object[]{a.patientId,pt.name,a.date,a.doctor,a.reason,a.status});}
        JTable t=table(m);JPanel top=new JPanel(new BorderLayout());top.setOpaque(false);top.add(heading("Appointments"),BorderLayout.WEST);
        JPanel actions=new JPanel(new FlowLayout(FlowLayout.RIGHT));actions.setOpaque(false);
        if(!signedIn.role.equals("ADMIN")){JButton add=button("+ Schedule");actions.add(add);add.addActionListener(e->{
            java.util.List<Patient> choices=new ArrayList<>();for(Patient pt:data.patients)if(visible(pt))choices.add(pt);
            if(choices.isEmpty()){alert("No patients available.");return;}
            JComboBox<String> patient=new JComboBox<>();for(Patient pt:choices)patient.addItem(pt.id+" - "+pt.name);
            JTextField date=new JTextField(LocalDate.now().plusDays(1).toString()),reason=new JTextField();
            if(JOptionPane.showConfirmDialog(frame,fields(new String[]{"Patient","Date (YYYY-MM-DD)","Reason"},new JComponent[]{patient,date,reason}),"Schedule Appointment",JOptionPane.OK_CANCEL_OPTION)!=JOptionPane.OK_OPTION)return;
            try{LocalDate d=LocalDate.parse(date.getText().trim(),DATE);if(d.isBefore(LocalDate.now())||reason.getText().isBlank())throw new IllegalArgumentException("Enter a future date and reason");
                Patient pt=choices.get(patient.getSelectedIndex());data.appointments.add(new Appointment(pt.id,d.toString(),signedIn.role.equals("DOCTOR")?signedIn.name:"Requested doctor",reason.getText().trim()));audit("Scheduled appointment for patient #"+pt.id);showDashboard();
            }catch(Exception ex){alert("Invalid appointment: "+ex.getMessage());}
        });}
        if(signedIn.role.equals("DOCTOR")){JButton complete=button("Mark Completed");actions.add(complete);complete.addActionListener(e->{int r=t.getSelectedRow();if(r<0){alert("Select an appointment.");return;}int pid=(int)m.getValueAt(r,0);String date=(String)m.getValueAt(r,2);for(Appointment a:data.appointments)if(a.patientId==pid&&a.date.equals(date)){a.status="Completed";audit("Completed appointment for #"+pid);break;}showDashboard();});}
        top.add(actions,BorderLayout.EAST);p.add(top,BorderLayout.NORTH);p.add(new JScrollPane(t),BorderLayout.CENTER);return p;
    }
    JPanel medicationsPanel(){JPanel p=page();DefaultTableModel m=model("Patient ID","Patient","Medication","Dose","Instructions");
        for(Medication med:data.medications){Patient pt=getPatient(med.patientId);if(pt!=null&&visible(pt))m.addRow(new Object[]{med.patientId,pt.name,med.name,med.dose,med.instructions});}
        JTable t=table(m);JPanel top=new JPanel(new BorderLayout());top.setOpaque(false);top.add(heading("Medications"),BorderLayout.WEST);
        if(signedIn.role.equals("DOCTOR")){JButton add=button("+ Add Medication");top.add(add,BorderLayout.EAST);add.addActionListener(e->{
            if(data.patients.isEmpty()){alert("Add a patient first.");return;}
            JComboBox<String> patient=new JComboBox<>();for(Patient pt:data.patients)patient.addItem(pt.id+" - "+pt.name);
            JTextField name=new JTextField(),dose=new JTextField(),instructions=new JTextField();
            if(JOptionPane.showConfirmDialog(frame,fields(new String[]{"Patient","Medication","Dose","Instructions"},new JComponent[]{patient,name,dose,instructions}),"Add Medication",JOptionPane.OK_CANCEL_OPTION)!=JOptionPane.OK_OPTION)return;
            if(name.getText().isBlank()||dose.getText().isBlank()){alert("Medication and dose are required.");return;}
            Patient pt=data.patients.get(patient.getSelectedIndex());data.medications.add(new Medication(pt.id,name.getText().trim(),dose.getText().trim(),instructions.getText().trim()));audit("Added medication for patient #"+pt.id);showDashboard();
        });}
        p.add(top,BorderLayout.NORTH);p.add(new JScrollPane(t),BorderLayout.CENTER);return p;
    }
    JPanel usersPanel(){JPanel p=page();DefaultTableModel m=model("Email","Name","Role","Active");for(User u:data.users)m.addRow(new Object[]{u.email,u.name,u.role,u.active});JTable t=table(m);
        JPanel top=new JPanel(new BorderLayout());top.setOpaque(false);top.add(heading("Account Administration"),BorderLayout.WEST);
        JButton add=button("+ Create Account");top.add(add,BorderLayout.EAST);add.addActionListener(e->{
            JTextField email=new JTextField(),name=new JTextField();JPasswordField pw=new JPasswordField();JComboBox<String> role=new JComboBox<>(new String[]{"DOCTOR","PATIENT","ADMIN"});
            if(JOptionPane.showConfirmDialog(frame,fields(new String[]{"Email","Name","Password (12+ chars)","Role"},new JComponent[]{email,name,pw,role}),"Create User",JOptionPane.OK_CANCEL_OPTION)!=JOptionPane.OK_OPTION)return;
            char[] password=pw.getPassword();try{
                String em=email.getText().trim().toLowerCase(Locale.ROOT);if(!em.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")||name.getText().isBlank()||password.length<12)throw new IllegalArgumentException("Valid email, name, and 12+ character password required");
                for(User u:data.users)if(u.email.equals(em))throw new IllegalArgumentException("Email already exists");
                data.users.add(new User(em,name.getText().trim(),(String)role.getSelectedItem(),passwordHash(password)));audit("Created account "+em);showDashboard();
            }catch(Exception ex){alert(ex.getMessage());}finally{Arrays.fill(password,'\0');}
        });p.add(top,BorderLayout.NORTH);p.add(new JScrollPane(t),BorderLayout.CENTER);return p;
    }
    JPanel auditPanel(){JPanel p=page();p.add(heading("Security Audit Log"),BorderLayout.NORTH);DefaultTableModel m=model("Timestamp","Account","Action");
        for(int i=data.events.size()-1;i>=0;i--){Event ev=data.events.get(i);if(signedIn.role.equals("ADMIN")||ev.actor.equals(signedIn.email))m.addRow(new Object[]{ev.when,ev.actor,ev.action});}
        p.add(new JScrollPane(table(m)),BorderLayout.CENTER);return p;
    }

    boolean recoveryMatches(User u,String input){if(u.recoveryHash==null)return false;boolean ok=checkPassword(input.toCharArray(),u.recoveryHash);if(ok){u.recoveryHash=null;audit("Used MFA recovery code");}return ok;}
    static String base32(byte[] b){String abc="ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";StringBuilder sb=new StringBuilder();int buffer=0,bits=0;for(byte x:b){buffer=(buffer<<8)|(x&255);bits+=8;while(bits>=5){bits-=5;sb.append(abc.charAt((buffer>>bits)&31));}}if(bits>0)sb.append(abc.charAt((buffer<<(5-bits))&31));return sb.toString();}
    static byte[] decode32(String s){String abc="ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";ByteArrayOutputStream out=new ByteArrayOutputStream();int buffer=0,bits=0;for(char ch:s.toUpperCase(Locale.ROOT).toCharArray()){int n=abc.indexOf(ch);if(n<0)continue;buffer=(buffer<<5)|n;bits+=5;if(bits>=8){bits-=8;out.write((buffer>>bits)&255);}}return out.toByteArray();}
    static boolean verifyTotp(String secret,String code){if(code==null||!code.matches("[0-9]{6}"))return false;try{byte[] key=decode32(secret);long counter=System.currentTimeMillis()/30000L;for(long c=counter-1;c<=counter+1;c++){byte[] msg=new byte[8];long n=c;for(int i=7;i>=0;i--){msg[i]=(byte)n;n>>>=8;}Mac mac=Mac.getInstance("HmacSHA1");mac.init(new SecretKeySpec(key,"HmacSHA1"));byte[] h=mac.doFinal(msg);int offset=h[h.length-1]&15;int val=((h[offset]&127)<<24)|((h[offset+1]&255)<<16)|((h[offset+2]&255)<<8)|(h[offset+3]&255);if(String.format("%06d",val%1000000).equals(code))return true;}}catch(Exception ex){}return false;}
    JPanel securityPanel(){JPanel p=page();p.add(heading("Account Security"),BorderLayout.NORTH);JPanel actions=new JPanel(new GridLayout(0,1,10,12));actions.setOpaque(false);
        JButton change=button("Change Password");change.addActionListener(e->{JPasswordField old=new JPasswordField(),next=new JPasswordField(),again=new JPasswordField();if(JOptionPane.showConfirmDialog(frame,fields(new String[]{"Current password","New password (12+ characters)","Confirm new password"},new JComponent[]{old,next,again}),"Change Password",JOptionPane.OK_CANCEL_OPTION)!=JOptionPane.OK_OPTION)return;char[] a=old.getPassword(),b=next.getPassword(),c=again.getPassword();try{if(!checkPassword(a,signedIn.hash)){alert("Current password is incorrect.");return;}if(b.length<12||!Arrays.equals(b,c)){alert("Use 12+ characters and matching passwords.");return;}signedIn.hash=passwordHash(b);audit("Changed account password");alert("Password updated.");}finally{Arrays.fill(a,'\0');Arrays.fill(b,'\0');Arrays.fill(c,'\0');}});actions.add(change);
        JButton mfa=button("Set Up / Disable Authenticator MFA");mfa.addActionListener(e->{if(signedIn.totpSecret!=null){String code=prompt("Enter current authenticator code to disable MFA:");if(!verifyTotp(signedIn.totpSecret,code)){alert("Invalid code. MFA remains enabled.");return;}signedIn.totpSecret=null;signedIn.recoveryHash=null;audit("Disabled MFA");alert("MFA disabled.");return;}byte[] bytes=new byte[20];RANDOM.nextBytes(bytes);String secret=base32(bytes);JTextArea instructions=new JTextArea("In your authenticator app, choose Add account > Enter setup key.\nAccount: "+signedIn.email+"\nSecret: "+secret+"\nType: Time-based (TOTP), 6 digits, 30 seconds.\n\nUse the code shown by the app to confirm setup.");instructions.setEditable(false);instructions.setLineWrap(true);instructions.setWrapStyleWord(true);instructions.setBackground(Color.WHITE);instructions.setPreferredSize(new Dimension(440,145));JOptionPane.showMessageDialog(frame,instructions,"Authenticator Setup",JOptionPane.INFORMATION_MESSAGE);String code=prompt("Enter the current 6-digit code to activate MFA:");if(!verifyTotp(secret,code)){alert("Verification failed; MFA was not enabled.");return;}byte[] recovery=new byte[12];RANDOM.nextBytes(recovery);String recoveryCode=Base64.getUrlEncoder().withoutPadding().encodeToString(recovery);signedIn.totpSecret=secret;signedIn.recoveryHash=passwordHash(recoveryCode.toCharArray());audit("Enabled MFA");JTextArea info=new JTextArea("MFA is enabled. Save this ONE-TIME recovery code offline:\n\n"+recoveryCode+"\n\nIt will not be shown again.");info.setEditable(false);JOptionPane.showMessageDialog(frame,info,"Recovery Code",JOptionPane.WARNING_MESSAGE);});actions.add(mfa);
        JTextArea notice=new JTextArea("Security features: PBKDF2 password hashing, AES-GCM encrypted storage, optional authenticator-based 2FA, single-use recovery code, login lockout, and inactivity logout.\n\nDo not enter real patient information. MFA requires accurate system time.");notice.setEditable(false);notice.setLineWrap(true);notice.setWrapStyleWord(true);notice.setBackground(Color.WHITE);notice.setBorder(new EmptyBorder(16,16,16,16));actions.add(notice);p.add(actions,BorderLayout.NORTH);return p;}
    JPanel medicalRecordsPanel(){JPanel p=page();p.add(heading("Vitals, Lab Results & Diagnoses"),BorderLayout.NORTH);JTabbedPane subtabs=tabs();subtabs.addTab("Vitals",recordTable("Vitals"));subtabs.addTab("Lab Results",recordTable("Labs"));subtabs.addTab("Diagnoses",recordTable("Diagnoses"));p.add(subtabs);return p;}
    JPanel recordTable(String kind){JPanel p=new JPanel(new BorderLayout(8,8));DefaultTableModel m=kind.equals("Vitals")?model("Patient ID","Date","Blood Pressure","Heart Rate","Temp F","Oxygen %"):kind.equals("Labs")?model("Patient ID","Date","Test","Result","Reference Range"):model("Patient ID","Date","Diagnosis","Code");
        if(kind.equals("Vitals"))for(Vital v:data.vitals){Patient pt=getPatient(v.patientId);if(pt!=null&&visible(pt))m.addRow(new Object[]{v.patientId,v.date,v.bloodPressure,v.heartRate,v.temperature,v.oxygen});}
        if(kind.equals("Labs"))for(Lab v:data.labs){Patient pt=getPatient(v.patientId);if(pt!=null&&visible(pt))m.addRow(new Object[]{v.patientId,v.date,v.test,v.result,v.reference});}
        if(kind.equals("Diagnoses"))for(Diagnosis v:data.diagnoses){Patient pt=getPatient(v.patientId);if(pt!=null&&visible(pt))m.addRow(new Object[]{v.patientId,v.date,v.name,v.code});}
        p.add(new JScrollPane(table(m)),BorderLayout.CENTER);
        if(signedIn.role.equals("DOCTOR")){JButton add=button("+ Add "+kind);add.addActionListener(e->{if(data.patients.isEmpty()){alert("Create a patient first.");return;}JComboBox<String> patient=new JComboBox<>();for(Patient pt:data.patients)patient.addItem(pt.id+" - "+pt.name);JTextField a=new JTextField(),b=new JTextField(),c=new JTextField(),d=new JTextField();String[] labels=kind.equals("Vitals")?new String[]{"Patient","Blood Pressure (e.g. 120/80)","Heart Rate","Temperature F","Oxygen %"}:kind.equals("Labs")?new String[]{"Patient","Test","Result","Reference Range"}:new String[]{"Patient","Diagnosis","Code"};JComponent[] inputs=kind.equals("Vitals")?new JComponent[]{patient,a,b,c,d}:kind.equals("Labs")?new JComponent[]{patient,a,b,c}:new JComponent[]{patient,a,b};if(JOptionPane.showConfirmDialog(frame,fields(labels,inputs),"Add "+kind,JOptionPane.OK_CANCEL_OPTION)!=JOptionPane.OK_OPTION)return;if(a.getText().isBlank()||b.getText().isBlank()){alert("Complete required fields.");return;}int id=data.patients.get(patient.getSelectedIndex()).id;try{if(kind.equals("Vitals")){if(!a.getText().matches("[0-9]{2,3}/[0-9]{2,3}"))throw new IllegalArgumentException("Use BP format 120/80");int hr=Integer.parseInt(b.getText());double temp=Double.parseDouble(c.getText());int o2=Integer.parseInt(d.getText());if(hr<20||hr>250||temp<90||temp>110||o2<50||o2>100)throw new IllegalArgumentException("Vitals outside supported demo ranges");data.vitals.add(new Vital(id,a.getText(),b.getText(),c.getText(),d.getText()));}else if(kind.equals("Labs")){data.labs.add(new Lab(id,a.getText(),b.getText(),c.getText()));}else{data.diagnoses.add(new Diagnosis(id,a.getText(),b.getText()));}audit("Added "+kind+" for patient #"+id);showDashboard();}catch(Exception ex){alert("Invalid record: "+ex.getMessage());}});p.add(add,BorderLayout.NORTH);}return p;}
    JPanel databasePanel(){JPanel p=page();p.add(heading("SQLite Database Export"),BorderLayout.NORTH);JTextArea info=new JTextArea("Optional relational export for fictional capstone data.\n\nTables: users, patients, appointments, medications, vitals, lab_results, diagnoses, audit_events.\n\nRequires the SQLite JDBC driver on your Java classpath. This export is NOT encrypted and should never contain real patient information. Password hashes, MFA secrets, and recovery codes are deliberately excluded.\n\nThe primary application datastore remains AES-GCM encrypted Java serialization.");info.setEditable(false);info.setLineWrap(true);info.setWrapStyleWord(true);info.setFont(new Font("SansSerif",Font.PLAIN,15));info.setBorder(new EmptyBorder(20,20,20,20));p.add(info,BorderLayout.CENTER);JButton export=button("Export Fictional Records to SQLite...");export.addActionListener(e->exportSqlite());p.add(export,BorderLayout.SOUTH);return p;}
    void exportSqlite(){JFileChooser chooser=new JFileChooser();chooser.setSelectedFile(new File("meditrack-demo.sqlite"));if(chooser.showSaveDialog(frame)!=JFileChooser.APPROVE_OPTION)return;Path target=chooser.getSelectedFile().toPath();if(Files.exists(target)){alert("Choose a new filename to avoid overwriting an existing database.");return;}try(Connection conn=DriverManager.getConnection("jdbc:sqlite:"+target.toAbsolutePath())){try(Statement st=conn.createStatement()){st.execute("CREATE TABLE users(email TEXT PRIMARY KEY,name TEXT,role TEXT,active INTEGER)");st.execute("CREATE TABLE patients(id INTEGER PRIMARY KEY,name TEXT,dob TEXT,phone TEXT,allergies TEXT,history TEXT)");st.execute("CREATE TABLE appointments(id INTEGER PRIMARY KEY,patient_id INTEGER REFERENCES patients(id),date TEXT,doctor TEXT,reason TEXT,status TEXT)");st.execute("CREATE TABLE medications(id INTEGER PRIMARY KEY,patient_id INTEGER REFERENCES patients(id),name TEXT,dose TEXT,instructions TEXT)");st.execute("CREATE TABLE vitals(id INTEGER PRIMARY KEY,patient_id INTEGER REFERENCES patients(id),date TEXT,blood_pressure TEXT,heart_rate TEXT,temperature TEXT,oxygen TEXT)");st.execute("CREATE TABLE lab_results(id INTEGER PRIMARY KEY,patient_id INTEGER REFERENCES patients(id),date TEXT,test TEXT,result TEXT,reference_range TEXT)");st.execute("CREATE TABLE diagnoses(id INTEGER PRIMARY KEY,patient_id INTEGER REFERENCES patients(id),date TEXT,name TEXT,code TEXT)");st.execute("CREATE TABLE audit_events(id INTEGER PRIMARY KEY,at TEXT,actor TEXT,action TEXT)");}conn.setAutoCommit(false);
        try(PreparedStatement q=conn.prepareStatement("INSERT INTO users VALUES(?,?,?,?)")){for(User u:data.users){q.setString(1,u.email);q.setString(2,u.name);q.setString(3,u.role);q.setInt(4,u.active?1:0);q.addBatch();}q.executeBatch();}
        try(PreparedStatement q=conn.prepareStatement("INSERT INTO patients VALUES(?,?,?,?,?,?)")){for(Patient v:data.patients){q.setInt(1,v.id);q.setString(2,v.name);q.setString(3,v.dob);q.setString(4,v.phone);q.setString(5,v.allergies);q.setString(6,v.history);q.addBatch();}q.executeBatch();}
        try(PreparedStatement q=conn.prepareStatement("INSERT INTO appointments(patient_id,date,doctor,reason,status) VALUES(?,?,?,?,?)")){for(Appointment v:data.appointments){q.setInt(1,v.patientId);q.setString(2,v.date);q.setString(3,v.doctor);q.setString(4,v.reason);q.setString(5,v.status);q.addBatch();}q.executeBatch();}
        try(PreparedStatement q=conn.prepareStatement("INSERT INTO medications(patient_id,name,dose,instructions) VALUES(?,?,?,?)")){for(Medication v:data.medications){q.setInt(1,v.patientId);q.setString(2,v.name);q.setString(3,v.dose);q.setString(4,v.instructions);q.addBatch();}q.executeBatch();}
        try(PreparedStatement q=conn.prepareStatement("INSERT INTO vitals(patient_id,date,blood_pressure,heart_rate,temperature,oxygen) VALUES(?,?,?,?,?,?)")){for(Vital v:data.vitals){q.setInt(1,v.patientId);q.setString(2,v.date);q.setString(3,v.bloodPressure);q.setString(4,v.heartRate);q.setString(5,v.temperature);q.setString(6,v.oxygen);q.addBatch();}q.executeBatch();}
        try(PreparedStatement q=conn.prepareStatement("INSERT INTO lab_results(patient_id,date,test,result,reference_range) VALUES(?,?,?,?,?)")){for(Lab v:data.labs){q.setInt(1,v.patientId);q.setString(2,v.date);q.setString(3,v.test);q.setString(4,v.result);q.setString(5,v.reference);q.addBatch();}q.executeBatch();}
        try(PreparedStatement q=conn.prepareStatement("INSERT INTO diagnoses(patient_id,date,name,code) VALUES(?,?,?,?)")){for(Diagnosis v:data.diagnoses){q.setInt(1,v.patientId);q.setString(2,v.date);q.setString(3,v.name);q.setString(4,v.code);q.addBatch();}q.executeBatch();}
        try(PreparedStatement q=conn.prepareStatement("INSERT INTO audit_events(at,actor,action) VALUES(?,?,?)")){for(Event v:data.events){q.setString(1,v.when);q.setString(2,v.actor);q.setString(3,v.action);q.addBatch();}q.executeBatch();}conn.commit();audit("Exported demo SQLite database");alert("SQLite export created: "+target.toAbsolutePath());}catch(Exception ex){alert("SQLite export failed. Install SQLite JDBC driver and add it to jGRASP classpath. Details: "+ex.getMessage());}}

}
